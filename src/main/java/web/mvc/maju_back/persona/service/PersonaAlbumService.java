package web.mvc.maju_back.persona.service;

import java.time.Instant;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.image.domain.Image;
import web.mvc.maju_back.image.exception.ImageNotFoundException;
import web.mvc.maju_back.image.repository.ImageRepository;
import web.mvc.maju_back.image.storage.ImageStorage;
import web.mvc.maju_back.member.domain.MemberStatus;
import web.mvc.maju_back.member.repository.MemberRepository;
import web.mvc.maju_back.persona.domain.Persona;
import web.mvc.maju_back.persona.dto.AlbumPhotoResponse;
import web.mvc.maju_back.persona.exception.InactiveMemberException;
import web.mvc.maju_back.persona.exception.PersonaNotFoundException;
import web.mvc.maju_back.persona.repository.PersonaRepository;

/** 페르소나 추억 앨범(persona_id가 있는 images 행)을 조회하고, 사진을 넣고, 이야기를 바꾸고, 지웁니다. */
@Service
@RequiredArgsConstructor
public class PersonaAlbumService {

    private final MemberRepository memberRepository;
    private final PersonaRepository personaRepository;
    private final ImageRepository imageRepository;

    /** 내 페르소나의 앨범 사진을 최근에 넣은 순서로 돌려줍니다. */
    @Transactional(readOnly = true)
    public List<AlbumPhotoResponse> getPhotos(Long memberId, Long personaId) {
        Persona persona = personaRepository.findByIdAndMemberIdAndDeletedAtIsNull(personaId, memberId)
                .orElseThrow(PersonaNotFoundException::new);
        return imageRepository.findByPersonaIdAndDeletedAtIsNullOrderByCreatedAtDescIdDesc(persona.getId()).stream()
                .map(AlbumPhotoResponse::from)
                .toList();
    }

    /** 내가 올린 사진(아직 앨범에 없는 것)을 앨범에 넣습니다. 남의 사진이나 이미 앨범에 있는 사진이면 404입니다. */
    @Transactional
    public AlbumPhotoResponse addPhoto(Long memberId, Long personaId, Long imageId, String caption) {
        Persona persona = lockPersona(memberId, personaId);
        Image image = imageRepository
                .findByIdAndStoragePathStartingWithAndDeletedAtIsNullAndPersonaIdIsNull(
                        imageId, ImageStorage.memberPrefix(memberId))
                .orElseThrow(ImageNotFoundException::new);
        image.addToAlbum(persona.getId(), normalize(caption));
        imageRepository.flush();
        return AlbumPhotoResponse.from(image);
    }

    /** 앨범 사진의 이야기를 바꿉니다. */
    @Transactional
    public AlbumPhotoResponse updateCaption(Long memberId, Long personaId, Long imageId, String caption) {
        Image image = findAlbumPhoto(memberId, personaId, imageId);
        image.changeCaption(normalize(caption));
        imageRepository.flush();
        return AlbumPhotoResponse.from(image);
    }

    /** 앨범 사진을 지웁니다. 행은 남기고 지운 시각만 적어서 사진도 더 이상 받을 수 없습니다. */
    @Transactional
    public void deletePhoto(Long memberId, Long personaId, Long imageId) {
        findAlbumPhoto(memberId, personaId, imageId).softDelete(Instant.now());
    }

    // 회원·페르소나 행을 잠가 페르소나 삭제·탈퇴와 겹치지 않게 합니다.
    private Persona lockPersona(Long memberId, Long personaId) {
        memberRepository.findForUpdateByIdAndStatusAndDeletedAtIsNull(memberId, MemberStatus.ACTIVE)
                .orElseThrow(InactiveMemberException::new);
        return personaRepository.findOwnedForUpdate(personaId, memberId)
                .orElseThrow(PersonaNotFoundException::new);
    }

    // 내 페르소나 앨범에 있는 사진 한 장을 찾습니다. 없으면 404입니다.
    private Image findAlbumPhoto(Long memberId, Long personaId, Long imageId) {
        Persona persona = lockPersona(memberId, personaId);
        return imageRepository.findByIdAndPersonaIdAndDeletedAtIsNull(imageId, persona.getId())
                .orElseThrow(ImageNotFoundException::new);
    }

    // 앞뒤 공백을 빼고, 비었으면 이야기가 없는 것(null)으로 저장합니다.
    private static String normalize(String caption) {
        if (caption == null || caption.isBlank()) {
            return null;
        }
        return caption.strip();
    }
}
