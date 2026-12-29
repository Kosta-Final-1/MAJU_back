package web.mvc.maju_back.chat.service;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import web.mvc.maju_back.chat.domain.ChatPromptTime;
import web.mvc.maju_back.memory.domain.MemoryInfo;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaRepository;

/**
 * 답장 프롬프트와 기억일 조회 도구에 쓸 기억일(인물의 날, 사용자의 날)을 글로 만듭니다.
 * AI 호출 동안 DB 연결을 붙잡지 않도록 짧은 읽기 전용 트랜잭션에서 값만 꺼냅니다.
 */
@Service
@RequiredArgsConstructor
public class ChatMemoryReader {

    // 시작값입니다. 프롬프트가 너무 길어지지 않게 인물의 날과 사용자의 날을 각각 최신 30개까지만 넣습니다.
    static final int MAX_MEMORY_COUNT = 30;
    // 시작값입니다. 기억 하나의 이야기는 200자까지만 넣습니다.
    static final int MAX_CONTENT_LENGTH = 200;
    private static final String PERSONA_SUBJECT = "PERSONA";
    private static final String USER_SUBJECT = "USER";
    private static final String LINE_SEPARATOR = "\n";

    private final PersonaRepository personaRepository;
    private final MemoryInfoRepository memoryInfoRepository;

    /**
     * 이 페르소나의 기억일을 글로 돌려줍니다. 하나도 없으면 빈 문자열입니다.
     * 소유 확인은 하지 않으므로 이미 확인한 페르소나 ID만 넘겨야 합니다.
     */
    @Transactional(readOnly = true)
    public String read(Long personaId) {
        return write(personaId, null);
    }

    /**
     * 이 페르소나의 기억일 중 오늘과 월·일이 같은 날만 글로 돌려줍니다. 하나도 없으면 빈 문자열입니다.
     * 날짜가 대략적인 기억은 오늘인지 알 수 없어 넣지 않습니다. 소유 확인은 read와 같이 하지 않습니다.
     */
    @Transactional(readOnly = true)
    public String readToday(Long personaId, LocalDate today) {
        return write(personaId, MonthDay.from(today));
    }

    // 기억일을 글로 만든다. onlyDay가 있으면 월·일이 같은 날만, null이면 모든 날을 넣는다.
    private String write(Long personaId, MonthDay onlyDay) {
        Persona persona = personaRepository.findById(personaId).orElseThrow(PersonaNotFoundException::new);

        List<String> personaLines = toLines(
                memoryInfoRepository.findPersonaMemories(personaId), PERSONA_SUBJECT, personaId, onlyDay);
        List<String> userLines = toLines(
                memoryInfoRepository.findUserMemories(persona.getMember().getId()),
                USER_SUBJECT, personaId, onlyDay);

        return Stream.of(section("[인물의 날]", personaLines), section("[사용자의 날]", userLines))
                .filter(section -> !section.isEmpty())
                .collect(Collectors.joining(LINE_SEPARATOR + LINE_SEPARATOR));
    }

    // 제목 아래에 기억 줄을 이어 붙인다. 기억이 없으면 빈 글자다.
    private String section(String title, List<String> lines) {
        return lines.isEmpty() ? "" : title + LINE_SEPARATOR + String.join(LINE_SEPARATOR, lines);
    }

    // 이 페르소나가 알아야 하는 기억만 한 줄씩 만든다.
    private List<String> toLines(List<MemoryInfo> memories, String subject, Long personaId, MonthDay onlyDay) {
        return memories.stream()
                .map(memory -> dateText(memory, subject, personaId, onlyDay).map(date -> toLine(memory, date)))
                .flatMap(Optional::stream)
                .limit(MAX_MEMORY_COUNT)
                .toList();
    }

    // 날짜를 찾는다. 다른 페르소나에게만 알려 준 기억이거나 onlyDay와 다른 날이면 비어 있다.
    private Optional<String> dateText(MemoryInfo memory, String subject, Long personaId, MonthDay onlyDay) {
        Stream<String> exactDates = memory.getExactMemories().stream()
                .filter(row -> isFor(row.getMemorySubject(), row.getPersona(), subject, personaId))
                .filter(row -> onlyDay == null || onlyDay.equals(MonthDay.from(row.getMemoryDate())))
                .map(row -> ChatPromptTime.formatDay(row.getMemoryDate()));
        if (onlyDay != null) {
            return exactDates.findFirst();
        }
        Stream<String> approxDates = memory.getApproxMemories().stream()
                .filter(row -> isFor(row.getMemorySubject(), row.getPersona(), subject, personaId))
                .map(row -> row.getMemoryDate());
        return Stream.concat(exactDates, approxDates).findFirst();
    }

    // 페르소나가 null인 기억은 모든 페르소나가 안다.
    private boolean isFor(String rowSubject, Persona rowPersona, String subject, Long personaId) {
        return subject.equals(rowSubject) && (rowPersona == null || personaId.equals(rowPersona.getId()));
    }

    // 예: - 2026년 3월 1일: 생일 (종류: 축하) 이야기: 같이 케이크를 먹었다
    private String toLine(MemoryInfo memory, String date) {
        StringBuilder line = new StringBuilder("- ").append(date).append(": ").append(oneLine(memory.getTitle()));
        if (!memory.getMemoryCategories().isEmpty()) {
            line.append(" (종류: ")
                    .append(memory.getMemoryCategories().stream().sorted().collect(Collectors.joining(", ")))
                    .append(')');
        }
        if (memory.getContent() != null && !memory.getContent().isBlank()) {
            line.append(" 이야기: ").append(cut(oneLine(memory.getContent())));
        }
        return line.toString();
    }

    // 줄바꿈이 있으면 다른 항목처럼 보일 수 있어 한 줄로 만든다.
    private String oneLine(String text) {
        return text.strip().replaceAll("\\s+", " ");
    }

    // 최대 글자 수까지만 남긴다. 이모지처럼 두 칸을 쓰는 글자를 반으로 자르지 않는다.
    private String cut(String text) {
        if (text.length() <= MAX_CONTENT_LENGTH) {
            return text;
        }
        int end = Character.isHighSurrogate(text.charAt(MAX_CONTENT_LENGTH - 1))
                ? MAX_CONTENT_LENGTH - 1 : MAX_CONTENT_LENGTH;
        return text.substring(0, end) + "…";
    }
}
