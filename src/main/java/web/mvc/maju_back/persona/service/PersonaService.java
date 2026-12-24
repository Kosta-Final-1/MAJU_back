package web.mvc.maju_back.persona.service;

import java.util.List;

import web.mvc.maju_back.persona.dto.PersonaCategoriesResponse;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaCreateResponse;
import web.mvc.maju_back.persona.dto.PersonaDetailResponse;
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaDraftSummary;
import web.mvc.maju_back.persona.dto.PersonaSummaryResponse;
import web.mvc.maju_back.persona.dto.PersonaUpdateRequest;

public interface PersonaService {

    /**
     * 작성 화면에 표시할 선택지를 관계·성격·말투로 나눠 반환합니다.
     */
    PersonaCategoriesResponse getPersonaCategories();

    /** 완성된 내 페르소나 목록을 최근에 고친 순서로 돌려준다. 지운 것과 만들고 있는(DRAFT) 것은 뺀다. */
    List<PersonaSummaryResponse> getPersonas(Long memberId);

    long countPersonas(Long memberId);

    /** 완성된 내 페르소나 한 개의 설정을 모두 돌려준다. 지운 것, 남의 것, DRAFT면 "없음"으로 답한다. */
    PersonaDetailResponse getPersona(Long memberId, Long personaId);

    /** 완성된 내 페르소나에서 보낸 항목만 고치고, 고친 뒤의 설정을 모두 돌려준다. */
    PersonaDetailResponse updatePersona(Long memberId, Long personaId, PersonaUpdateRequest request);

    /** 완성된 내 페르소나를 지운다. 지운 뒤에는 목록·상세에서 보이지 않는다. */
    void deletePersona(Long memberId, Long personaId);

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

    /** 고른 페르소나만 ACTIVE로 두고 나머지 완성된 페르소나는 INACTIVE로 바꿉니다. */
    List<PersonaSummaryResponse> selectActivePersonas(Long memberId, List<Long> personaIds);

    /** 만료 후보를 한 묶음씩 정리하고, 스케줄러가 다음 묶음을 처리할지 판단할 수 있도록 조회 건수를 반환합니다. */
    int deleteExpiredDrafts();
}
