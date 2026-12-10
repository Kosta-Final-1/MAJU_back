package web.mvc.maju_back.persona.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Sort;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaCategory;
import web.mvc.maju_back.persona.domain.PersonaCategoryStatus;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.dto.PersonaCategoryResponse;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaCreateResponse;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaCategoryNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;
import web.mvc.maju_back.persona.repository.PersonaRepository;

class PersonaServiceTest {

    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final PersonaRepository personaRepository = mock(PersonaRepository.class);
    private final PersonaCategoryRepository personaCategoryRepository = mock(PersonaCategoryRepository.class);

    private final PersonaService personaService =
            new PersonaServiceImpl(memberRepository, personaRepository, personaCategoryRepository);

    @Test
    void createsDraftPersonaWithCategoryNameAsRelationship() {
        givenActiveMember();
        PersonaCategory category = new PersonaCategory("가족", "설명", PersonaCategoryStatus.RELATIONSHIP);
        when(personaCategoryRepository.findByIdAndStatus(1L, PersonaCategoryStatus.RELATIONSHIP))
                .thenReturn(Optional.of(category));
        // 실제 save처럼 받은 엔티티를 그대로 돌려줘야 응답 DTO 변환이 동작한다
        when(personaRepository.save(any(Persona.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        personaService.createPersona(1L, null, createRequest(1L));

        // 응답 DTO에는 관계 설명이 없으므로 저장 직전의 엔티티를 붙잡아 검사한다
        ArgumentCaptor<Persona> captor = ArgumentCaptor.forClass(Persona.class);
        verify(personaRepository).save(captor.capture());
        Persona saved = captor.getValue();

        assertEquals(PersonaStatus.DRAFT, saved.getStatus());
        assertEquals("가족", saved.getPersonaInfo().getRelationshipDescription());
    }

    @Test
    void throwsWhenRelationshipCategoryDoesNotExist() {
        givenActiveMember();
        when(personaCategoryRepository.findByIdAndStatus(999L, PersonaCategoryStatus.RELATIONSHIP))
                .thenReturn(Optional.empty());

        assertThrows(PersonaCategoryNotFoundException.class,
                () -> personaService.createPersona(1L, null, createRequest(999L)));

        verify(personaRepository, never()).save(any());
    }

    @Test
    void throwsWhenMemberIsNotActive() {
        // 탈퇴가 먼저 커밋되면 ACTIVE 조건의 잠금 조회 결과가 비어 있다
        when(memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(1L, MemberStatus.ACTIVE))
                .thenReturn(Optional.empty());

        assertThrows(InactiveMemberException.class, () -> personaService.createPersona(1L, null, createRequest(1L)));

        verify(personaRepository, never()).save(any());
    }

    @Test
    void returnsExistingPersonaWhenSameKeyIsRetried() {
        givenActiveMember();
        UUID idempotencyKey = UUID.randomUUID();
        PersonaInfo info = new PersonaInfo("할아버지", "할아버지", "가족", null, null, null);
        Persona existing = Persona.create(mock(Member.class), info, idempotencyKey);
        when(personaRepository.findByMemberIdAndIdempotencyKey(1L, idempotencyKey))
                .thenReturn(Optional.of(existing));

        PersonaCreateResponse response = personaService.createPersona(1L, idempotencyKey, createRequest(1L));

        assertSame(PersonaStatus.DRAFT, response.status());
        // 재시도는 이미 성공한 작업이므로 카테고리 검증도, 새 저장도 하지 않아야 한다
        verify(personaCategoryRepository, never()).findByIdAndStatus(any(), any());
        verify(personaRepository, never()).save(any());
    }

    @Test
    void returnsRelationshipCategories() {
        List<PersonaCategory> categories = List.of(
                new PersonaCategory("가족", "설명", PersonaCategoryStatus.RELATIONSHIP),
                new PersonaCategory("반려동물", "설명", PersonaCategoryStatus.RELATIONSHIP)
        );
        when(personaCategoryRepository.findAllByStatus(eq(PersonaCategoryStatus.RELATIONSHIP), any(Sort.class)))
                .thenReturn(categories);

        List<PersonaCategoryResponse> result = personaService.getPersonaCategories();

        assertEquals(2, result.size());
        assertEquals("가족", result.get(0).name());
        assertEquals("반려동물", result.get(1).name());
    }

    private void givenActiveMember() {
        when(memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(1L, MemberStatus.ACTIVE))
                .thenReturn(Optional.of(mock(Member.class)));
    }

    private PersonaCreateRequest createRequest(Long categoryId) {
        return new PersonaCreateRequest(categoryId, "할아버지", "할아버지", null, null, null);
    }
}
