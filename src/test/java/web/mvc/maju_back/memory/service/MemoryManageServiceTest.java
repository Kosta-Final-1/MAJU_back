package web.mvc.maju_back.memory.service;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.memory.domain.ApproxMemory;
import web.mvc.maju_back.memory.domain.ExactMemory;
import web.mvc.maju_back.memory.domain.MemoryInfo;
import web.mvc.maju_back.memory.domain.constant.Season;
import web.mvc.maju_back.memory.domain.constant.YearApprox;
import web.mvc.maju_back.memory.dto.MemorySummaryResponse;
import web.mvc.maju_back.memory.dto.MemoryUpdateRequest;
import web.mvc.maju_back.memory.exception.InvalidDateException;
import web.mvc.maju_back.memory.exception.MemoryNotFoundException;
import web.mvc.maju_back.memory.repository.ApproxMemoryRepository;
import web.mvc.maju_back.memory.repository.ExactMemoryRepository;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class) //스프링 없이 서비스만
@Slf4j
class MemoryManageServiceTest {

    @Mock
    private MemoryInfoRepository memoryInfoRepository;
    @Mock
    private ExactMemoryRepository exactMemoryRepository;
    @Mock
    private ApproxMemoryRepository approxMemoryRepository;
    @Mock
    private PersonaRepository personaRepository;
    @Mock
    private MemberRepository memberRepository;
    @InjectMocks
    private MemoryServiceImpl memoryService;

    //============= 삭제 =============//

    @Test
    @DisplayName("기억 삭제")
    void deleteMemory() {
        activeMember(1L);
        MemoryInfo memoryInfo = ownedMemory(1L);

        memoryService.deleteMemory(1L, 10L);

        assertNotNull(memoryInfo.getDeletedAt()); //삭제 시각이 남았는지 확인
    }

    @Test
    @DisplayName("다른 회원의 기억은 삭제할 수 없다")
    void deleteOthersMemory() {
        activeMember(2L);
        MemoryInfo memoryInfo = ownedMemory(1L);

        //기억 주인은 1번인데 2번 회원이 삭제
        assertThrows(MemoryNotFoundException.class, () -> memoryService.deleteMemory(2L, 10L));
        assertNull(memoryInfo.getDeletedAt());
    }

    @Test
    @DisplayName("삭제된 기억은 조회할 수 없다")
    void getDeletedMemory() {
        ownedMemory(1L).markDeleted(Instant.now());

        assertThrows(MemoryNotFoundException.class, () -> memoryService.getMemory(1L, 10L));
    }

    @Test
    @DisplayName("활성 회원이 아니면 삭제할 수 없다")
    void deleteByInactiveMember() {
        inactiveMember(1L);

        assertThrows(ResponseStatusException.class, () -> memoryService.deleteMemory(1L, 10L));

        verify(memoryInfoRepository, never()).findById(any()); //기억을 조회하기 전에 막는다
    }

    //============= 상세 조회 =============//

    @Test
    @DisplayName("정확한 날짜의 기억 상세 조회")
    void getExactMemory() {
        MemoryInfo memoryInfo = ownedMemory(1L);
        ExactMemory row = ExactMemory.create(persona(3L), memoryInfo, "USER", LocalDate.of(2026, 3, 1));
        when(exactMemoryRepository.findByMemoryInfoId(10L)).thenReturn(List.of(row));

        var response = memoryService.getMemory(1L, 10L);

        log.info("response = {}", response);
        assertEquals("2026-03-01", response.date());
        assertEquals(2026, response.year());
        assertEquals(Set.of(3L), response.personaIds());
    }

    @Test
    @DisplayName("대략적인 날짜는 칸별 값으로 다시 나눈다")
    void getApproxMemory() {
        MemoryInfo memoryInfo = ownedMemory(1L);
        //"먼 훗날"은 띄어쓰기가 있는 경계값
        ApproxMemory row = ApproxMemory.create(null, memoryInfo, "USER", "먼 훗날 겨울 언젠가");
        when(approxMemoryRepository.findByMemoryInfoId(10L)).thenReturn(List.of(row));

        var response = memoryService.getMemory(1L, 10L);

        assertEquals(YearApprox.FAR_FUTURE, response.yearApprox());
        assertEquals(Season.WINTER, response.season());
        assertNull(response.day());
        assertTrue(response.personaIds().isEmpty()); //모든 페르소나
    }

    //============= 수정 =============//

    @Test
    @DisplayName("대략적인 날짜를 정확한 날짜로 수정")
    void updateApproxToExact() {
        activeMember(1L);
        MemoryInfo memoryInfo = ownedMemory(1L);
        List<ApproxMemory> oldRows = List.of(ApproxMemory.create(null, memoryInfo, "USER", "오래전 봄 언젠가"));
        when(approxMemoryRepository.findByMemoryInfoId(10L)).thenReturn(oldRows);

        var response = memoryService.updateMemory(1L, 10L, exactRequest(null, 2025, 5, 5));

        assertEquals("2025-05-05", response.date());
        assertEquals("수정한 제목", memoryInfo.getTitle());
        verify(approxMemoryRepository).deleteAll(oldRows); //이전 날짜 행 삭제
        verify(exactMemoryRepository).save(any()); //새 날짜 행 저장
    }

    @Test
    @DisplayName("페르소나의 기억은 수정해도 대상이 바뀌지 않는다")
    void updatePersonaMemory() {
        activeMember(1L);
        MemoryInfo memoryInfo = ownedMemory(1L);
        ExactMemory oldRow = ExactMemory.create(persona(3L), memoryInfo, "PERSONA", LocalDate.of(2024, 1, 1));
        when(exactMemoryRepository.findByMemoryInfoId(10L)).thenReturn(List.of(oldRow));

        //요청에는 5번을 보내지만 기존 3번이 유지되어야 함
        var response = memoryService.updateMemory(1L, 10L, exactRequest(Set.of(5L), 2025, 5, 5));

        assertEquals(Set.of(3L), response.personaIds());
    }

    @Test
    @DisplayName("달력에 없는 날짜로는 수정할 수 없다")
    void updateInvalidDate() {
        assertThrows(InvalidDateException.class,
                () -> memoryService.updateMemory(1L, 10L, exactRequest(null, 2025, 2, 30)));

        verify(memoryInfoRepository, never()).findById(any()); //조회하기 전에 막는다
    }

    @Test
    @DisplayName("내 것이 아닌 페르소나에게는 수정해 저장할 수 없다")
    void updateWithOthersPersona() {
        activeMember(1L);
        ownedMemory(1L);
        when(personaRepository.findByIdAndMemberIdAndDeletedAtIsNull(9L, 1L)).thenReturn(Optional.empty());

        assertThrows(PersonaNotFoundException.class,
                () -> memoryService.updateMemory(1L, 10L, exactRequest(Set.of(9L), 2025, 5, 5)));
    }

    @Test
    @DisplayName("활성 회원이 아니면 수정할 수 없다")
    void updateByInactiveMember() {
        inactiveMember(1L);

        assertThrows(ResponseStatusException.class,
                () -> memoryService.updateMemory(1L, 10L, exactRequest(null, 2025, 5, 5)));

        verify(memoryInfoRepository, never()).findById(any());
    }

    //============= 목록 조회 =============//

    @Test
    @DisplayName("나의 기억 목록은 기억마다 한 줄씩 나온다")
    void getMyMemories() {
        MemoryInfo exact = memory(mock(Member.class), 11L);
        ReflectionTestUtils.setField(exact, "exactMemories", List.of(
                ExactMemory.create(namedPersona(3L, "냥이"), exact, "USER", LocalDate.of(2026, 3, 1)),
                ExactMemory.create(namedPersona(5L, "멍이"), exact, "USER", LocalDate.of(2026, 3, 1))));
        MemoryInfo approx = memory(mock(Member.class), 10L);
        ReflectionTestUtils.setField(approx, "approxMemories", List.of(
                ApproxMemory.create(null, approx, "USER", "오래전 봄 언젠가")));
        when(memoryInfoRepository.findUserMemories(1L)).thenReturn(List.of(exact, approx));

        var response = memoryService.getMyMemories(1L);

        assertEquals(2, response.size());
        assertEquals(List.of(
                new MemorySummaryResponse.PersonaSummary(3L, "냥이"),
                new MemorySummaryResponse.PersonaSummary(5L, "멍이")), response.get(0).personas()); //행 2개가 한 줄로 묶임
        assertFalse(response.get(0).allPersonas());
        assertTrue(response.get(0).exactDate());
        assertFalse(response.get(1).exactDate());
        assertTrue(response.get(1).allPersonas());
        assertTrue(response.get(1).personas().isEmpty());
    }

    @Test
    @DisplayName("내 것이 아닌 페르소나의 기억 목록은 조회할 수 없다")
    void getOthersPersonaMemories() {
        when(personaRepository.findByIdAndMemberIdAndDeletedAtIsNull(9L, 1L)).thenReturn(Optional.empty());

        assertThrows(PersonaNotFoundException.class, () -> memoryService.getPersonaMemories(1L, 9L));

        verify(memoryInfoRepository, never()).findPersonaMemories(any());
    }

    //============= 테스트 데이터 =============//

    private MemoryInfo memory(Member member, Long memoryId) {
        MemoryInfo memoryInfo = MemoryInfo.create(member, "내 생일", Set.of("기념"), "생일 파티");
        ReflectionTestUtils.setField(memoryInfo, "id", memoryId); //번호는 DB가 만들기 때문에 직접 넣는다
        return memoryInfo;
    }

    //ownerId 회원이 가진 10번 기억이 조회되도록 준비
    private MemoryInfo ownedMemory(Long ownerId) {
        Member member = mock(Member.class);
        when(member.getId()).thenReturn(ownerId);
        MemoryInfo memoryInfo = memory(member, 10L);
        when(memoryInfoRepository.findById(10L)).thenReturn(Optional.of(memoryInfo));
        return memoryInfo;
    }

    //수정·삭제는 회원 행을 잠그고 시작하므로 활성 회원이 조회되게 준비
    private void activeMember(Long memberId) {
        when(memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE))
                .thenReturn(Optional.of(mock(Member.class)));
    }

    //탈퇴했거나 비활성인 회원은 조회 결과가 없다
    private void inactiveMember(Long memberId) {
        when(memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE))
                .thenReturn(Optional.empty());
    }

    private Persona persona(Long personaId) {
        Persona persona = mock(Persona.class);
        when(persona.getId()).thenReturn(personaId);
        return persona;
    }

    private Persona namedPersona(Long personaId, String name) {
        PersonaInfo info = mock(PersonaInfo.class);
        when(info.getName()).thenReturn(name);
        Persona persona = persona(personaId);
        when(persona.getPersonaInfo()).thenReturn(info);
        return persona;
    }

    private MemoryUpdateRequest exactRequest(Set<Long> personaId, int year, int month, int day) {
        //personaId, title, year, yearApprox, month, season, day, categories, content
        return new MemoryUpdateRequest(personaId, "수정한 제목", year, null, month, null, day, null, null);
    }
}
