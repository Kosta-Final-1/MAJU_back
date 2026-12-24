package web.mvc.maju_back.persona.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Sort;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.memory.repository.ApproxMemoryRepository;
import web.mvc.maju_back.memory.repository.ExactMemoryRepository;
import web.mvc.maju_back.memory.repository.MemoryInfoRepository;
import web.mvc.maju_back.persona.analysis.repository.KakaoAnalysisJobRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaCategory;
import web.mvc.maju_back.persona.domain.PersonaCategoryStatus;
import web.mvc.maju_back.persona.domain.PersonaStatus;
import web.mvc.maju_back.persona.dto.PersonaCategoriesResponse;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;
import web.mvc.maju_back.persona.repository.PersonaRepository;
import web.mvc.maju_back.subscription.service.PersonaLimitService;

class PersonaServiceTest {

    private final MemberRepository memberRepository = mock(MemberRepository.class);
    private final PersonaRepository personaRepository = mock(PersonaRepository.class);
    private final KakaoAnalysisJobRepository analysisJobRepository = mock(KakaoAnalysisJobRepository.class);
    private final PersonaCategoryRepository personaCategoryRepository = mock(PersonaCategoryRepository.class);

    private final PersonaService personaService =
            new PersonaServiceImpl(memberRepository, personaRepository, personaCategoryRepository,
                    mock(MemoryInfoRepository.class), mock(ExactMemoryRepository.class),
                    mock(ApproxMemoryRepository.class), mock(PersonaLimitService.class), analysisJobRepository);

    @Test
    void createsDraftPersonaWithSubmittedDescriptionStrings() {
        givenActiveMember();
        // 실제 save처럼 받은 엔티티를 그대로 돌려줘야 응답 DTO 변환이 동작한다
        when(personaRepository.save(any(Persona.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        personaService.createPersona(1L, createRequest());

        // 응답 DTO에는 관계 설명이 없으므로 저장 직전의 엔티티를 붙잡아 검사한다
        ArgumentCaptor<Persona> captor = ArgumentCaptor.forClass(Persona.class);
        verify(personaRepository).save(captor.capture());
        Persona saved = captor.getValue();

        assertEquals(PersonaStatus.DRAFT, saved.getStatus());
        assertEquals("가족,친구", saved.getPersonaInfo().getRelationshipDescription());
        assertEquals("다정함,차분함", saved.getPersonaInfo().getPersonalityDescription());
        assertEquals("존댓말,정중하게", saved.getPersonaInfo().getSpeechStyle());
    }

    @Test
    void throwsWhenMemberIsNotActive() {
        // 탈퇴가 먼저 커밋되면 ACTIVE 조건의 잠금 조회 결과가 비어 있다
        when(memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(1L, MemberStatus.ACTIVE))
                .thenReturn(Optional.empty());

        assertThrows(InactiveMemberException.class, () -> personaService.createPersona(1L, createRequest()));

        verify(personaRepository, never()).save(any());
    }

    @Test
    void groupsCategoriesByStatus() {
        // 종류가 섞여 조회돼도 각 묶음에 맞게 나뉘고, 묶음 안에서는 조회 순서가 유지되어야 한다
        when(personaCategoryRepository.findAll(Sort.by("id"))).thenReturn(List.of(
                new PersonaCategory("가족", "설명", PersonaCategoryStatus.RELATIONSHIP),
                new PersonaCategory("반말", "설명", PersonaCategoryStatus.SPEECH),
                new PersonaCategory("다정한", "설명", PersonaCategoryStatus.PERSONALITY),
                new PersonaCategory("반려동물", "설명", PersonaCategoryStatus.RELATIONSHIP)
        ));

        PersonaCategoriesResponse result = personaService.getPersonaCategories();

        assertEquals(List.of("가족", "반려동물"), names(result.relationships()));
        assertEquals(List.of("다정한"), names(result.personalities()));
        assertEquals(List.of("반말"), names(result.speechStyles()));
    }

    @Test
    void returnsEmptyListsWhenNoCategoryExists() {
        when(personaCategoryRepository.findAll(Sort.by("id"))).thenReturn(List.of());

        PersonaCategoriesResponse result = personaService.getPersonaCategories();

        assertEquals(List.of(), result.relationships());
        assertEquals(List.of(), result.personalities());
        assertEquals(List.of(), result.speechStyles());
    }

    private List<String> names(List<PersonaCategoriesResponse.PersonaCategoryResponse> categories) {
        return categories.stream().map(PersonaCategoriesResponse.PersonaCategoryResponse::name).toList();
    }

    private void givenActiveMember() {
        when(memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(1L, MemberStatus.ACTIVE))
                .thenReturn(Optional.of(mock(Member.class)));
    }

    /** 프론트가 선택값을 콤마로 연결한 요청을 만듭니다. */
    private PersonaCreateRequest createRequest() {
        return new PersonaCreateRequest("할아버지", "할아버지", "가족,친구", "다정함,차분함", "존댓말,정중하게", null);
    }
}
