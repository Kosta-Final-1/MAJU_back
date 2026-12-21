package web.mvc.maju_back.persona.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.persona.dto.PersonaImageRequest;
import web.mvc.maju_back.persona.service.PersonaImageService;

/** 페르소나 프로필 사진 연결 API입니다. 사진 파일은 먼저 POST /api/images로 올립니다. */
@RestController
@RequiredArgsConstructor
public class PersonaImageController {

    private final PersonaImageService personaImageService;

    /** 프로필 사진을 바꾸거나(imageId) 지웁니다(null). 성공하면 204입니다. */
    @PutMapping("/api/personas/{personaId}/image")
    public ResponseEntity<Void> changeImage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long personaId,
            @Valid @RequestBody PersonaImageRequest request
    ) {
        personaImageService.changeImage(Long.valueOf(jwt.getSubject()), personaId, request.imageId());
        return ResponseEntity.noContent().build();
    }
}
