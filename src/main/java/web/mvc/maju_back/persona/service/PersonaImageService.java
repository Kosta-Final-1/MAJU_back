package web.mvc.maju_back.persona.service;

import java.time.Instant;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.image.service.ImageService;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaRepository;

/** 페르소나 프로필 사진을 연결하거나 지웁니다. 만드는 중인 초안과 완성한 페르소나 모두 바꿀 수 있습니다. */
@Service
@RequiredArgsConstructor
public class PersonaImageService {

    private final MemberRepository memberRepository;
    private final PersonaRepository personaRepository;
    private final ImageService imageService;

    /** 회원·페르소나 행을 잠근 뒤 내 이미지인지 확인하고 연결합니다. imageId가 null이면 사진을 지웁니다. */
    @Transactional
    public void changeImage(Long memberId, Long personaId, Long imageId) {
        memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .orElseThrow(InactiveMemberException::new);
        Persona persona = personaRepository.findOwnedForUpdate(personaId, memberId)
                .orElseThrow(PersonaNotFoundException::new);
        if (imageId != null) {
            imageService.requireOwned(imageId, memberId);
        }
        persona.changeImage(imageId, Instant.now());
    }
}
