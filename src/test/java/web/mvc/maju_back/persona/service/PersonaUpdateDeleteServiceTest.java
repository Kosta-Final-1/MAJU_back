package web.mvc.maju_back.persona.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.dto.PersonaDetailResponse;
import web.mvc.maju_back.persona.dto.PersonaUpdateRequest;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;
import web.mvc.maju_back.persona.repository.PersonaRepository;

class PersonaUpdateDeleteServiceTest {

    private static final Long MEMBER_ID = 1L;
    private static final Long PERSONA_ID = 10L;

    private final PersonaRepository personaRepository = mock(PersonaRepository.class);

    private final PersonaService personaService = new PersonaServiceImpl(
            mock(MemberRepository.class), personaRepository, mock(PersonaCategoryRepository.class));

    @Test
    void updatesOnlyGivenFields() {
        stubFound(persona());

        PersonaDetailResponse result = personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest(null, null, null, null, "존댓말", null));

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
        stubFound(persona());

        PersonaDetailResponse result = personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest(null, null, null, "", null, null));

        // 빈 값("")은 null이 아니라서 "비우기"로 저장된다
        assertEquals("", result.personalityDescription());
        assertEquals("하루", result.name());
    }

    @Test
    void recordsUpdatedTimeWhenUpdating() {
        Persona persona = persona();
        stubFound(persona);

        personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest("레이", null, null, null, null, null));

        // 이름은 다른 테이블에 있어서, 서비스가 수정 시각을 직접 기록해야 목록 순서가 바뀐다
        assertNotNull(persona.getUpdatedAt());
    }

    @Test
    void recordsDeletedTimeWhenDeleting() {
        Persona persona = persona();
        stubFound(persona);

        personaService.deletePersona(MEMBER_ID, PERSONA_ID);

        assertNotNull(persona.getDeletedAt());
    }

    @Test
    void throwsWhenPersonaToUpdateIsMissing() {
        // 없는 것, 남의 것, DRAFT, 지운 것 모두 조회 조건에 걸러져 결과가 비어 있다
        when(personaRepository.findByIdAndMemberIdAndStatusNotAndDeletedAtIsNull(
                PERSONA_ID, MEMBER_ID, PersonaStatus.DRAFT))
                .thenReturn(Optional.empty());

        assertThrows(PersonaNotFoundException.class, () -> personaService.updatePersona(MEMBER_ID, PERSONA_ID,
                new PersonaUpdateRequest("레이", null, null, null, null, null)));
    }

    @Test
    void throwsWhenPersonaToDeleteIsMissing() {
        when(personaRepository.findByIdAndMemberIdAndStatusNotAndDeletedAtIsNull(
                PERSONA_ID, MEMBER_ID, PersonaStatus.DRAFT))
                .thenReturn(Optional.empty());

        assertThrows(PersonaNotFoundException.class, () -> personaService.deletePersona(MEMBER_ID, PERSONA_ID));
    }

    /**
     * 조회 메서드는 (페르소나 ID, 회원 ID) 순서로만 준비해 둔다.
     * 서비스가 두 값을 거꾸로 넘기면 준비한 값과 맞지 않아 404 예외가 나서 테스트가 실패한다.
     */
    private void stubFound(Persona persona) {
        when(personaRepository.findByIdAndMemberIdAndStatusNotAndDeletedAtIsNull(
                PERSONA_ID, MEMBER_ID, PersonaStatus.DRAFT))
                .thenReturn(Optional.of(persona));
    }

    private Persona persona() {
        Persona persona = Persona.create(mock(Member.class),
                new PersonaInfo("하루", "자기", "연인", "다정한", "반말", "기념일을 챙긴다"));
        persona.activate();
        return persona;
    }
}
