package web.mvc.maju_back.persona.service;

import java.util.List;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.domain.PersonaCategory;
import web.mvc.maju_back.persona.domain.PersonaCategoryStatus;
import web.mvc.maju_back.persona.domain.PersonaInfo;
import web.mvc.maju_back.persona.dto.PersonaCategoryResponse;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaCreateResponse;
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
    public PersonaCreateResponse createPersona(Long memberId, PersonaCreateRequest request) {
        PersonaCategory category = personaCategoryRepository
                .findByIdAndStatus(request.categoryId(), PersonaCategoryStatus.RELATIONSHIP)
                .orElseThrow(PersonaCategoryNotFoundException::new);

        Member member = memberRepository.getReferenceById(memberId);

        PersonaInfo info = new PersonaInfo(
                request.name(),
                request.userCallName(),
                category.getName(),
                request.personalityDescription(),
                request.speechStyle(),
                request.backgroundRules()
        );

        Persona persona = personaRepository.save(Persona.create(member, info));

        return PersonaCreateResponse.from(persona);
    }
}
