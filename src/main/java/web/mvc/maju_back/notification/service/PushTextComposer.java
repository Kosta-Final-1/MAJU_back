package web.mvc.maju_back.notification.service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import web.mvc.maju_back.notification.ai.PushTextRequest;
import web.mvc.maju_back.notification.ai.PushTextWriter;
import web.mvc.maju_back.notification.domain.OccasionType;

/**
 * 새로 저장할 알림 계획의 문구를 페르소나 말투로 AI가 다시 쓴 문구로 바꾼다.
 * 저장하기 전에 한 번만 부른다. 재시도 때는 저장된 문구를 그대로 보내므로 AI를 다시 부르지 않는다.
 * AI가 실패하거나 쓸 수 없는 결과면 고정 문구를 그대로 둔다.
 */
@Component
public class PushTextComposer {

    // OpenAI가 멈추면 한 건에 몇 분씩 걸릴 수 있다. 연속으로 이만큼 실패하면 이번 실행의 나머지는 고정 문구로 보낸다.
    static final int MAX_CONSECUTIVE_FAILURES = 2;

    // 발송 기록 키(예: HOLIDAY:CHRISTMAS:MORNING)의 조각을 나누는 글자다.
    private static final String KEY_SEPARATOR = ":";

    private final PersonaToneReader toneReader;
    private final PushTextWriter writer;
    private final boolean enabled;

    // 기본값은 꺼짐이다. 공용 application.properties를 고치지 않고, 켤 때만 환경변수로 넣는다.
    public PushTextComposer(
            PersonaToneReader toneReader,
            PushTextWriter writer,
            @Value("${app.notification.anniversary.ai-text.enabled:false}") boolean enabled) {
        this.toneReader = toneReader;
        this.writer = writer;
        this.enabled = enabled;
    }

    /** 계획마다 문구를 AI 문구로 바꾼 목록을 돌려준다. 순서와 문구 외의 값은 그대로다. */
    public List<PlannedNotification> compose(
            List<PlannedNotification> plans, NotificationSlot slot, Optional<Holiday> holiday) {
        if (!enabled || plans.isEmpty()) {
            return plans;
        }
        Map<Long, PersonaTone> tones = toneReader.read(personaIds(plans));
        List<PlannedNotification> composed = new ArrayList<>();
        int failures = 0;
        for (PlannedNotification plan : plans) {
            PersonaTone tone = tones.get(plan.personaId());
            if (tone == null || failures >= MAX_CONSECUTIVE_FAILURES) {
                composed.add(plan);
                continue;
            }
            Optional<String> text = writer.write(request(plan, tone, slot, holiday));
            failures = text.isPresent() ? 0 : failures + 1;
            composed.add(text.map(content -> withContent(plan, content)).orElse(plan));
        }
        return composed;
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
