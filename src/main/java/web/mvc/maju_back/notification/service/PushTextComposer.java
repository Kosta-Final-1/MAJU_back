package web.mvc.maju_back.notification.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import web.mvc.maju_back.notification.ai.PushTextRequest;
import web.mvc.maju_back.notification.ai.PushTextWriter;
import web.mvc.maju_back.notification.domain.OccasionType;

/**
 * 새로 저장할 알림 계획의 문구를 페르소나 말투로 AI가 다시 쓴 문구로 바꾼다.
 * 저장하기 전에 한 번만 부른다. 재시도 때는 저장된 문구를 그대로 보내므로 AI를 다시 부르지 않는다.
 * AI가 실패하거나 쓸 수 없는 결과면 고정 문구를 그대로 둔다.
 */
@Slf4j
@Component
public class PushTextComposer {

    // OpenAI가 멈추면 한 건에 몇 분씩 걸릴 수 있다. 연속으로 이만큼 실패하면 이번 실행의 나머지는 고정 문구로 보낸다.
    static final int MAX_CONSECUTIVE_FAILURES = 2;

    // AI가 느리게라도 계속 성공하면 실패 횟수로는 멈추지 않는다. 이 시간이 지나면 남은 계획은 고정 문구로 보낸다.
    // 이 단계가 끝나야 저장과 기존 미발송 알림 발송이 시작되므로, 알림이 늦어지는 시간을 여기서 묶어 둔다.
    static final Duration AI_TIME_BUDGET = Duration.ofSeconds(60);

    // 발송 기록 키(예: HOLIDAY:CHRISTMAS:MORNING)의 조각을 나누는 글자다.
    private static final String KEY_SEPARATOR = ":";

    // AI 호출을 남은 시간만큼만 기다리려고 다른 스레드에서 부른다. 요청마다 만들면 닫을 때 호출이 끝나길 기다리므로 하나를 계속 쓴다.
    private final ExecutorService aiExecutor = Executors.newVirtualThreadPerTaskExecutor();

    private final PersonaToneReader toneReader;
    private final PushTextWriter writer;
    private final Clock clock;
    private final boolean enabled;

    // 기본값은 꺼짐이다. 공용 application.properties를 고치지 않고, 켤 때만 환경변수로 넣는다.
    public PushTextComposer(
            PersonaToneReader toneReader,
            PushTextWriter writer,
            Clock clock,
            @Value("${app.notification.anniversary.ai-text.enabled:false}") boolean enabled) {
        this.toneReader = toneReader;
        this.writer = writer;
        this.clock = clock;
        this.enabled = enabled;
    }

    /** 계획마다 문구를 AI 문구로 바꾼 목록을 돌려준다. 순서와 문구 외의 값은 그대로다. */
    public List<PlannedNotification> compose(
            List<PlannedNotification> plans, NotificationSlot slot, Optional<Holiday> holiday) {
        if (!enabled || plans.isEmpty()) {
            return plans;
        }
        // 말투 조회 시간도 예산에 넣으려고, 조회보다 먼저 마감 시각을 정한다.
        Instant deadline = clock.instant().plus(AI_TIME_BUDGET);
        Map<Long, PersonaTone> tones = readTones(plans);
        List<PlannedNotification> composed = new ArrayList<>();
        int failures = 0;
        for (PlannedNotification plan : plans) {
            PersonaTone tone = tones.get(plan.personaId());
            Duration remaining = Duration.between(clock.instant(), deadline);
            // 서버가 꺼지는 중이면(인터럽트) 남은 계획도 AI를 부르지 않는다.
            boolean stopped = Thread.currentThread().isInterrupted();
            if (tone == null || failures >= MAX_CONSECUTIVE_FAILURES || !remaining.isPositive() || stopped) {
                composed.add(plan);
                continue;
            }
            Optional<String> text = rewrite(plan, tone, slot, holiday, remaining);
            failures = text.isPresent() ? 0 : failures + 1;
            composed.add(text.map(content -> withContent(plan, content)).orElse(plan));
        }
        return composed;
    }

    /** 서버가 꺼질 때 남아 있는 AI 호출을 멈춘다. */
    @PreDestroy
    void shutdown() {
        aiExecutor.shutdownNow();
    }

    // 요청을 만드는 중 예상 못 한 값(모르는 키 등)이 나와도 이 계획만 고정 문구로 두고 나머지는 계속한다.
    private Optional<String> rewrite(PlannedNotification plan, PersonaTone tone, NotificationSlot slot,
            Optional<Holiday> holiday, Duration remaining) {
        PushTextRequest request;
        try {
            request = request(plan, tone, slot, holiday);
        } catch (RuntimeException e) {
            log.warn("알림 문구 AI 요청 만들기 실패, 고정 문구로 보냄 personaId={} error={}",
                    plan.personaId(), e.getClass().getSimpleName());
            return Optional.empty();
        }
        return writeWithin(request, remaining);
    }

    /**
     * 남은 시간까지만 AI 결과를 기다린다. 시간이 지나면 기다림을 멈추고 실패로 본다.
     * 시간을 넘긴 요청은 뒤에서 클라이언트 타임아웃으로 끝나며, 그 결과는 쓰지 않는다.
     */
    private Optional<String> writeWithin(PushTextRequest request, Duration remaining) {
        Future<Optional<String>> future = aiExecutor.submit(() -> writer.write(request));
        try {
            return future.get(remaining.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            future.cancel(true);
            log.warn("알림 문구 AI 생성 시간 초과, 고정 문구로 보냄 personaId={}", request.personaId());
            return Optional.empty();
        } catch (InterruptedException e) {
            future.cancel(true);
            // 인터럽트 표시를 되살려, 반복문이 남은 계획에서 AI를 부르지 않게 한다.
            Thread.currentThread().interrupt();
            return Optional.empty();
        } catch (ExecutionException e) {
            // writer는 실패를 빈 값으로 돌려주지만, 예외가 새어 나와도 고정 문구로 보낸다.
            log.warn("알림 문구 AI 생성 실패 personaId={} error={}",
                    request.personaId(), e.getCause().getClass().getSimpleName());
            return Optional.empty();
        }
    }

    // 말투 조회는 문구를 꾸미는 데만 쓴다. 실패해도 알림 발송까지 멈추지 않도록, 빈 결과로 바꿔 고정 문구로 보낸다.
    private Map<Long, PersonaTone> readTones(List<PlannedNotification> plans) {
        try {
            return toneReader.read(personaIds(plans));
        } catch (RuntimeException e) {
            log.warn("알림 문구용 말투 조회 실패, 고정 문구로 보냄 error={}", e.getClass().getSimpleName());
            return Map.of();
        }
    }

    // 같은 페르소나가 여러 계획에 나와도 한 번만 읽는다.
    private Set<Long> personaIds(List<PlannedNotification> plans) {
        Set<Long> ids = new LinkedHashSet<>();
        plans.forEach(plan -> ids.add(plan.personaId()));
        return ids;
    }

    // 지금의 고정 문구를 전할 내용(base_text)으로 넘긴다. AI는 뜻은 두고 말투만 바꾼다.
    private PushTextRequest request(
            PlannedNotification plan, PersonaTone tone, NotificationSlot slot, Optional<Holiday> holiday) {
        return new PushTextRequest(
                tone.personaId(),
                tone.name(),
                tone.userCallName(),
                tone.relationship(),
                tone.personality(),
                tone.speechStyle(),
                tone.analysisSummary(),
                tone.analysisExpressions(),
                occasionLabel(plan.occasionKey(), holiday),
                slotLabel(slot),
                plan.content());
    }

    private PlannedNotification withContent(PlannedNotification plan, String content) {
        return new PlannedNotification(plan.memberId(), plan.memoryInfoId(), plan.personaId(),
                plan.occasionKey(), plan.occasionDate(), plan.title(), content);
    }

    // 기억 카테고리나 제목은 넣지 않는다. 개인적인 내용을 외부 AI로 보내지 않으려는 것이다.
    private String occasionLabel(String occasionKey, Optional<Holiday> holiday) {
        OccasionType type = OccasionType.valueOf(occasionKey.substring(0, occasionKey.indexOf(KEY_SEPARATOR)));
        return switch (type) {
            case MEMORY -> "사용자와 함께한 기억이 있는 날";
            case UNDATED -> "사용자가 예전에 기억을 남겨 둔 날";
            case HOLIDAY -> holiday.map(this::holidayName).orElse("공휴일");
        };
    }

    // default를 두지 않아서, 공휴일을 추가하고 이름을 빠뜨리면 컴파일 오류로 알 수 있다.
    private String holidayName(Holiday holiday) {
        return switch (holiday) {
            case NEW_YEAR -> "새해 첫날";
            case VALENTINES_DAY -> "밸런타인데이";
            case WHITE_DAY -> "화이트데이";
            case BLACK_DAY -> "블랙데이";
            case CHILDRENS_DAY -> "어린이날";
            case PARENTS_DAY -> "어버이날";
            case TEACHERS_DAY -> "스승의 날";
            case LIBERATION_DAY -> "광복절";
            case HANGUL_DAY -> "한글날";
            case HALLOWEEN -> "핼러윈";
            case PEPERO_DAY -> "빼빼로데이";
            case CHRISTMAS_EVE -> "크리스마스이브";
            case CHRISTMAS -> "크리스마스";
            case NEW_YEARS_EVE -> "한 해의 마지막 날";
        };
    }

    private String slotLabel(NotificationSlot slot) {
        return switch (slot) {
            case MORNING -> "아침";
            case AFTERNOON -> "오후";
            case EVENING -> "저녁";
        };
    }
}
