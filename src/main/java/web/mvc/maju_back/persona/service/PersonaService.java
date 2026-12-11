package web.mvc.maju_back.persona.service;

import java.util.List;

import web.mvc.maju_back.persona.dto.PersonaCategoryResponse;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaCreateResponse;
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaDraftSummary;

public interface PersonaService {

    /**
     * 성격 태그는 MAJU-20의 별도 API로 제공하므로 관계(RELATIONSHIP) 카테고리만 반환
     */
    List<PersonaCategoryResponse> getPersonaCategories();

    /**
     * 새 페르소나는 DRAFT로 시작합니다.
     */
    PersonaCreateResponse createPersona(Long memberId, PersonaCreateRequest request);

    /** 회원이 이어 쓸 수 있는 초안의 요약 목록을 제공합니다. */
    List<PersonaDraftSummary> getDrafts(Long memberId);

    /** 회원이 선택한 초안의 작성 내용을 복원할 수 있도록 상세정보를 제공합니다. */
    PersonaDraftResponse getDraft(Long memberId, Long personaId);

    /** 기존 초안에 편집 폼을 저장해 같은 페르소나 ID로 작업을 이어가게 합니다. */
    PersonaDraftResponse updateDraft(Long memberId, Long personaId, PersonaCreateRequest request);

    /** 최종 생성 요청에서 초안을 활성화된 페르소나로 전환합니다. */
    PersonaDraftResponse activateDraft(Long memberId, Long personaId);

    /** 만료 후보를 한 묶음씩 정리하고, 스케줄러가 다음 묶음을 처리할지 판단할 수 있도록 조회 건수를 반환합니다. */
    int deleteExpiredDrafts();
}
