package web.mvc.maju_back.persona.controller;

import java.net.URI;
import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.persona.dto.AlbumPhotoCreateRequest;
import web.mvc.maju_back.persona.dto.AlbumPhotoResponse;
import web.mvc.maju_back.persona.dto.AlbumPhotoUpdateRequest;
import web.mvc.maju_back.persona.service.PersonaAlbumService;

/** 페르소나 추억 앨범 API입니다. 사진 파일은 먼저 POST /api/images로 올리고 받은 번호로 넣습니다. */
@RestController
@RequestMapping("/api/personas/{personaId}/album-photos")
@RequiredArgsConstructor
public class PersonaAlbumController {

    private final PersonaAlbumService personaAlbumService;

    /** 앨범 사진 목록(최근에 넣은 순). */
    @GetMapping
    public ResponseEntity<List<AlbumPhotoResponse>> getPhotos(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long personaId
    ) {
        return ResponseEntity.ok(personaAlbumService.getPhotos(Long.valueOf(jwt.getSubject()), personaId));
    }

    /** 올린 사진을 앨범에 넣습니다. 성공하면 201입니다. */
    @PostMapping
    public ResponseEntity<AlbumPhotoResponse> addPhoto(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long personaId,
            @Valid @RequestBody AlbumPhotoCreateRequest request
    ) {
        AlbumPhotoResponse photo = personaAlbumService.addPhoto(
                Long.valueOf(jwt.getSubject()), personaId, request.imageId(), request.caption());
        return ResponseEntity.created(URI.create("/api/personas/" + personaId + "/album-photos/" + photo.imageId()))
                .body(photo);
    }

    /** 사진 이야기를 바꿉니다. */
    @PatchMapping("/{imageId}")
    public ResponseEntity<AlbumPhotoResponse> updateCaption(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long personaId,
            @PathVariable Long imageId,
            @Valid @RequestBody AlbumPhotoUpdateRequest request
    ) {
        return ResponseEntity.ok(personaAlbumService.updateCaption(
                Long.valueOf(jwt.getSubject()), personaId, imageId, request.caption()));
    }

    /** 앨범 사진을 지웁니다. 성공하면 204입니다. */
    @DeleteMapping("/{imageId}")
    public ResponseEntity<Void> deletePhoto(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long personaId,
            @PathVariable Long imageId
    ) {
        personaAlbumService.deletePhoto(Long.valueOf(jwt.getSubject()), personaId, imageId);
        return ResponseEntity.noContent().build();
    }
}
