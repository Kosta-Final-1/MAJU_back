package web.mvc.maju_back.chat.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.memory.domain.ApproxMemory;
import web.mvc.maju_back.memory.domain.ExactMemory;
import web.mvc.maju_back.memory.domain.MemoryInfo;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.repository.PersonaRepository;

/** ChatMemoryReader가 이 페르소나가 알아야 하는 기억일만 글로 만드는지 확인하는 테스트 */
class ChatMemoryReaderTest {

    private static final Long MEMBER_ID = 3L;
    private static final Long PERSONA_ID = 12L;

    private final PersonaRepository personaRepository = mock(PersonaRepository.class);
    private final MemoryInfoRepository memoryInfoRepository = mock(MemoryInfoRepository.class);
    private final ChatMemoryReader reader = new ChatMemoryReader(personaRepository, memoryInfoRepository);

    private Persona persona;

    @BeforeEach
    void setUp() {
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(MEMBER_ID);
        persona = persona(PERSONA_ID);
        when(persona.getMember()).thenReturn(member);
        when(personaRepository.findById(PERSONA_ID)).thenReturn(Optional.of(persona));
        when(memoryInfoRepository.findPersonaMemories(PERSONA_ID)).thenReturn(List.of());
        when(memoryInfoRepository.findUserMemories(MEMBER_ID)).thenReturn(List.of());
    }

    /** 정확한 날짜와 대략적인 날짜를 인물의 날과 사용자의 날로 나눠 쓴다. */
    @Test
    void writesPersonaAndUserDays() {
        MemoryInfo birthday = memory("생일", Set.of("축하"), "같이\n케이크를 먹었다");
        ExactMemory exact = ExactMemory.create(persona, birthday, "PERSONA", LocalDate.of(2020, 3, 1));
        when(birthday.getExactMemories()).thenReturn(List.of(exact));
        when(memoryInfoRepository.findPersonaMemories(PERSONA_ID)).thenReturn(List.of(birthday));

        MemoryInfo trip = memory("첫 여행", Set.of(), null);
        ApproxMemory approx = ApproxMemory.create(null, trip, "USER", "오래전 봄 언젠가");
        when(trip.getApproxMemories()).thenReturn(List.of(approx));
        when(memoryInfoRepository.findUserMemories(MEMBER_ID)).thenReturn(List.of(trip));

        assertEquals("[인물의 날]\n- 2020년 3월 1일: 생일 (종류: 축하) 이야기: 같이 케이크를 먹었다\n\n"
                + "[사용자의 날]\n- 오래전 봄 언젠가: 첫 여행", reader.read(PERSONA_ID));
    }

    /** 다른 페르소나에게만 알려 준 사용자의 날은 넣지 않는다. */
    @Test
    void excludesDaysSharedOnlyWithOtherPersona() {
        Persona other = persona(99L);
        MemoryInfo secret = memory("둘만의 비밀", Set.of("비밀"), null);
        ExactMemory row = ExactMemory.create(other, secret, "USER", LocalDate.of(2025, 5, 5));
        when(secret.getExactMemories()).thenReturn(List.of(row));
        when(memoryInfoRepository.findUserMemories(MEMBER_ID)).thenReturn(List.of(secret));

        assertEquals("", reader.read(PERSONA_ID));
    }

    /** 오늘의 기억일에는 연도와 상관없이 월·일이 같은 날만 넣고, 대략적인 날은 넣지 않는다. */
    @Test
    void readsOnlyDaysMatchingToday() {
        MemoryInfo birthday = memory("생일", Set.of(), null);
        ExactMemory sameDay = ExactMemory.create(persona, birthday, "PERSONA", LocalDate.of(2020, 3, 1));
        when(birthday.getExactMemories()).thenReturn(List.of(sameDay));
        MemoryInfo promise = memory("약속", Set.of(), null);
        ExactMemory otherDay = ExactMemory.create(persona, promise, "PERSONA", LocalDate.of(2026, 3, 2));
        when(promise.getExactMemories()).thenReturn(List.of(otherDay));
        when(memoryInfoRepository.findPersonaMemories(PERSONA_ID)).thenReturn(List.of(promise, birthday));

        MemoryInfo trip = memory("첫 여행", Set.of(), null);
        ApproxMemory approx = ApproxMemory.create(null, trip, "USER", "오래전 봄 언젠가");
        when(trip.getApproxMemories()).thenReturn(List.of(approx));
        when(memoryInfoRepository.findUserMemories(MEMBER_ID)).thenReturn(List.of(trip));

        assertEquals("[인물의 날]\n- 2020년 3월 1일: 생일",
                reader.readToday(PERSONA_ID, LocalDate.of(2026, 3, 1)));
    }

    /** 긴 이야기는 정해진 글자 수까지만 넣는다. */
    @Test
    void cutsLongContent() {
        MemoryInfo memory = memory("긴 이야기", Set.of(), "가".repeat(ChatMemoryReader.MAX_CONTENT_LENGTH + 1));
        ExactMemory row = ExactMemory.create(persona, memory, "PERSONA", LocalDate.of(2025, 5, 5));
        when(memory.getExactMemories()).thenReturn(List.of(row));
        when(memoryInfoRepository.findPersonaMemories(PERSONA_ID)).thenReturn(List.of(memory));

        String text = reader.read(PERSONA_ID);

        assertTrue(text.endsWith("가…"));
        assertFalse(text.contains("가".repeat(ChatMemoryReader.MAX_CONTENT_LENGTH + 1)));
    }

    // 번호만 있는 페르소나를 만든다.
    private Persona persona(Long id) {
        Persona result = mock(Persona.class);
        when(result.getId()).thenReturn(id);
        return result;
    }

    // 날짜 행이 없는 기억을 만든다. 날짜 행은 테스트에서 따로 정한다.
    private MemoryInfo memory(String title, Set<String> categories, String content) {
        MemoryInfo memory = mock(MemoryInfo.class);
        when(memory.getTitle()).thenReturn(title);
        when(memory.getMemoryCategories()).thenReturn(categories);
        when(memory.getContent()).thenReturn(content);
        when(memory.getExactMemories()).thenReturn(List.of());
        when(memory.getApproxMemories()).thenReturn(List.of());
        return memory;
    }
}
