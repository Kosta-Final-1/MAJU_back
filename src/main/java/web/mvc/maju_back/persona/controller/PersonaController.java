package web.mvc.maju_back.persona.controller;

import java.net.URI;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaCreateResponse;
import web.mvc.maju_back.persona.service.PersonaService;

@RestController
@RequestMapping("/api/personas")
@RequiredArgsConstructor
public class PersonaController {

    private final PersonaService personaService;

    /**
     * 회원 ID는 요청 본문이 아니라 위조할 수 없는 토큰에서 꺼내고, 생성된 페르소나 주소를 Location으로 알려준다.
     * Idempotency-Key 헤더가 있으면 같은 키의 재시도에 처음 결과를 돌려준다.
     */
    @PostMapping
    public ResponseEntity<PersonaCreateResponse> createPersona(
            @AuthenticationPrincipal Jwt jwt,
            @RequestHeader(value = "Idempotency-Key", required = false) UUID idempotencyKey,
            @Valid @RequestBody PersonaCreateRequest request
    ) {
        PersonaCreateResponse response = personaService.createPersona(
                Long.valueOf(jwt.getSubject()),
                idempotencyKey,
                request);
        return ResponseEntity.created(URI.create("/api/personas/" + response.personaId())).body(response);
    }
}
