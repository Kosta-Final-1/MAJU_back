package web.mvc.maju_back.persona.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.memory.repository.ApproxMemoryRepository;
import web.mvc.maju_back.memory.repository.ExactMemoryRepository;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;
import web.mvc.maju_back.persona.analysis.domain.KakaoAnalysisJob;
import web.mvc.maju_back.persona.analysis.dto.KakaoAnalysisResult;
import web.mvc.maju_back.persona.analysis.exception.AnalysisJobNotFoundException;
import web.mvc.maju_back.persona.analysis.repository.KakaoAnalysisJobRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.dto.PersonaDetailResponse;
import web.mvc.maju_back.persona.dto.PersonaUpdateRequest;
import web.mvc.maju_back.persona.exception.AnalysisNotCompletedException;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;
import web.mvc.maju_back.persona.repository.PersonaRepository;
import web.mvc.maju_back.subscription.service.PersonaLimitService;

class PersonaUpdateDeleteServiceTest {

    private static final Long MEMBER_ID = 1L;
    private static final Long PERSONA_ID = 10L;

    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final PersonaRepository personaRepository = mock(PersonaRepository.class);
    private final KakaoAnalysisJobRepository analysisJobRepository = mock(KakaoAnalysisJobRepository.class);

    private final PersonaService personaService = new PersonaServiceImpl(
            memberRepository, personaRepository, mock(PersonaCategoryRepository.class),
            mock(MemoryInfoRepository.class), mock(ExactMemoryRepository.class), mock(ApproxMemoryRepository.class),
            mock(PersonaLimitService.class), analysisJobRepository);

    /** 대부분의 테스트는 탈퇴하지 않은 회원이 요청한 상황이라, 회원 잠금은 기본으로 성공하게 해 둔다. */
    @BeforeEach
    void setUp() {
        when(memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(MEMBER_ID, MemberStatus.ACTIVE))
                .thenReturn(Optional.of(mock(Member.class)));
    }

    /** 분석 번호를 보내면 연결하고, 다음에 안 보내면 연결을 그대로 둔다. */
    @Test
    void connectsAnalysisAndKeepsItWhenNotSent() {
        Persona persona = activePersona();
        stubFound(persona);
        KakaoAnalysisJob job = KakaoAnalysisJob.create(mock(Member.class), "하루");
        job.complete(new KakaoAnalysisResult(List.of(), List.of(), "반말을 쓴다.", List.of("ㅎㅎ")));
        when(analysisJobRepository.findByIdAndMemberId(3L, MEMBER_ID)).thenReturn(Optional.of(job));

        personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest(null, null, null, null, "반말", null, 3L));
        personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest("레이", null, null, null, null, null, null));

        assertEquals(job, persona.getPersonaInfo().getKakaoAnalysisJob());
    }

    @Test
    void rejectsUnknownOrUnfinishedAnalysis() {
        stubFound(activePersona());
        PersonaUpdateRequest request = new PersonaUpdateRequest(null, null, null, null, null, null, 3L);

        when(analysisJobRepository.findByIdAndMemberId(3L, MEMBER_ID)).thenReturn(Optional.empty());
        assertThrows(AnalysisJobNotFoundException.class,
                () -> personaService.updatePersona(MEMBER_ID, PERSONA_ID, request));

        when(analysisJobRepository.findByIdAndMemberId(3L, MEMBER_ID))
                .thenReturn(Optional.of(KakaoAnalysisJob.create(mock(Member.class), "하루")));
        assertThrows(AnalysisNotCompletedException.class,
                () -> personaService.updatePersona(MEMBER_ID, PERSONA_ID, request));
    }

    @Test
    void updatesOnlyGivenFields() {
        stubFound(activePersona());

        PersonaDetailResponse result = personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest(null, null, null, null, "존댓말", null, null));

        // 말투만 보냈으니 말투만 바뀌고, 안 보낸(null) 항목은 원래 값 그대로여야 한다
        assertEquals("존댓말", result.speechStyle());
        assertEquals("하루", result.name());
        assertEquals("자기", result.userCallName());
        assertEquals("연인", result.relationshipDescription());
        assertEquals("다정한", result.personalityDescription());
        assertEquals("기념일을 챙긴다", result.backgroundRules());
    }

    @Test
    void clearsOptionalFieldWithEmptyString() {
        stubFound(activePersona());

        PersonaDetailResponse result = personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest(null, null, null, "", null, null, null));

        // 빈 값("")은 null이 아니라서 "비우기"로 저장된다
        assertEquals("", result.personalityDescription());
        assertEquals("하루", result.name());
    }

    @Test
    void recordsUpdatedTimeAndSavesBeforeResponding() {
        Persona persona = activePersona();
        stubFound(persona);

        personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest("레이", null, null, null, null, null, null));

        // 이름은 다른 테이블에 있어서, 서비스가 수정 시각을 직접 기록해야 목록 순서가 바뀐다
        assertNotNull(persona.getUpdatedAt());
        // 응답의 수정 시각이 DB와 같도록, 응답을 만들기 전에 먼저 저장해야 한다
        verify(personaRepository).flush();
    }

    @Test
    void recordsDeletedTimeWhenDeleting() {
        Persona persona = activePersona();
        stubFound(persona);

        personaService.deletePersona(MEMBER_ID, PERSONA_ID);

        assertNotNull(persona.getDeletedAt());
    }

    @Test
    void throwsWhenPersonaToUpdateIsMissing() {
        // 없는 것, 남의 것, 지운 것은 잠그는 조회 조건에 걸러져 결과가 비어 있다
        when(personaRepository.findOwnedForUpdate(PERSONA_ID, MEMBER_ID)).thenReturn(Optional.empty());

        assertThrows(PersonaNotFoundException.class, () -> personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest("레이", null, null, null, null, null, null)));
    }

    @Test
    void throwsWhenPersonaToDeleteIsMissing() {
        when(personaRepository.findOwnedForUpdate(PERSONA_ID, MEMBER_ID)).thenReturn(Optional.empty());

        assertThrows(PersonaNotFoundException.class, () -> personaService.deletePersona(MEMBER_ID, PERSONA_ID));
    }

    @Test
    void throwsWhenUpdatingDraft() {
        Persona draft = draftPersona();
        stubFound(draft);

        // 잠그는 조회는 초안도 가져오므로, 서비스가 직접 걸러서 404로 답해야 한다
        assertThrows(PersonaNotFoundException.class, () -> personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest("레이", null, null, null, null, null, null)));
        assertEquals("하루", draft.getPersonaInfo().getName());
    }

    @Test
    void throwsWhenDeletingDraft() {
        Persona draft = draftPersona();
        stubFound(draft);

        assertThrows(PersonaNotFoundException.class, () -> personaService.deletePersona(MEMBER_ID, PERSONA_ID));
        assertNull(draft.getDeletedAt());
    }

    @Test
    void rejectsUpdateAndDeleteFromWithdrawnMember() {
        // 탈퇴가 먼저 끝난 회원은 활성 회원 잠금에서 찾지 못한다
        when(memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(MEMBER_ID, MemberStatus.ACTIVE))
                .thenReturn(Optional.empty());
        Persona persona = activePersona();
        stubFound(persona);

        assertThrows(InactiveMemberException.class, () -> personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest("레이", null, null, null, null, null, null)));
        assertThrows(InactiveMemberException.class, () -> personaService.deletePersona(MEMBER_ID, PERSONA_ID));

        // 막힌 요청은 페르소나를 바꾸지 않아야 한다
        assertEquals("하루", persona.getPersonaInfo().getName());
        assertNull(persona.getDeletedAt());
    }

    /**
     * 잠그는 조회는 (페르소나 ID, 회원 ID) 순서로만 준비해 둔다.
     * 서비스가 두 값을 거꾸로 넘기면 준비한 값과 맞지 않아 404 예외가 나서 테스트가 실패한다.
     */
    private void stubFound(Persona persona) {
        when(personaRepository.findOwnedForUpdate(PERSONA_ID, MEMBER_ID)).thenReturn(Optional.of(persona));
    }

    private Persona activePersona() {
        Persona persona = draftPersona();
        persona.activate();
        return persona;
    }

    private Persona draftPersona() {
        return Persona.create(mock(Member.class),
                new PersonaInfo("하루", "자기", "연인", "다정한", "반말", "기념일을 챙긴다"));
    }
}
