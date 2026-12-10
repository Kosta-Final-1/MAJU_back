package web.mvc.maju_back.persona.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaCategory;
import web.mvc.maju_back.persona.domain.PersonaCategoryStatus;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.dto.PersonaCategoryResponse;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaCreateResponse;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaCategoryNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaCategoryRepository;
import web.mvc.maju_back.persona.repository.PersonaRepository;

@Service
@RequiredArgsConstructor
public class PersonaServiceImpl implements PersonaService {

    private final MemberRepository memberRepository;
    private final PersonaRepository personaRepository;
    private final PersonaCategoryRepository personaCategoryRepository;

    @Override
    @Transactional(readOnly = true)
    public List<PersonaCategoryResponse> getPersonaCategories() {
        List<PersonaCategory> categories = personaCategoryRepository
                .findAllByStatus(PersonaCategoryStatus.RELATIONSHIP, Sort.by("id"));
        return categories.stream().map(PersonaCategoryResponse::from).toList();
    }

    @Override
    @Transactional
    public PersonaCreateResponse createPersona(Long memberId, UUID idempotencyKey, PersonaCreateRequest request) {
        // 탈퇴·프로필 수정과 같은 회원 행 잠금을 잡아, 탈퇴가 먼저 커밋되면 생성이 저장되지 않게 한다
        Member member = memberRepository
                .findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .orElseThrow(InactiveMemberException::new);

        // 잠금 뒤에 확인해야 같은 키의 동시 재시도도 먼저 커밋된 결과를 보게 된다
        if (idempotencyKey != null) {
            Optional<Persona> existing = personaRepository.findByMemberIdAndIdempotencyKey(memberId, idempotencyKey);
            if (existing.isPresent()) {
                return PersonaCreateResponse.from(existing.get());
            }
        }

        PersonaCategory category = personaCategoryRepository
                .findByIdAndStatus(request.categoryId(), PersonaCategoryStatus.RELATIONSHIP)
                .orElseThrow(PersonaCategoryNotFoundException::new);

        PersonaInfo info = new PersonaInfo(
                request.name(),
                request.userCallName(),
                category.getName(),
                request.personalityDescription(),
                request.speechStyle(),
                request.backgroundRules()
        );

        Persona persona = personaRepository.save(Persona.create(member, info, idempotencyKey));

        return PersonaCreateResponse.from(persona);
    }
}
