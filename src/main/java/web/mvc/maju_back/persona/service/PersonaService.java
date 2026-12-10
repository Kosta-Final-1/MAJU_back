package web.mvc.maju_back.persona.service;

import java.util.List;
import java.util.UUID;

import web.mvc.maju_back.persona.dto.PersonaCategoryResponse;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaCreateResponse;

public interface PersonaService {

    /**
     * 성격 태그는 MAJU-20의 별도 API로 제공하므로 관계(RELATIONSHIP) 카테고리만 반환
     */
    List<PersonaCategoryResponse> getPersonaCategories();

    /**
     * 선택한 관계(RELATIONSHIP) 카테고리의 이름을 관계(RELATIONSHIP) 설명으로 저장하고, 새 페르소나는 DRAFT로 시작
     * 같은 idempotencyKey로 재요청하면 새로 만들지 않고 처음 결과를 반환
     */
    PersonaCreateResponse createPersona(Long memberId, UUID idempotencyKey, PersonaCreateRequest request);
}
