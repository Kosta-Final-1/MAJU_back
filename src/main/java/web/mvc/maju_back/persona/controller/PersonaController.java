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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.persona.dto.PersonaActiveRequest;
import web.mvc.maju_back.persona.dto.PersonaCountResponse;
import web.mvc.maju_back.persona.dto.PersonaCreateRequest;
import web.mvc.maju_back.persona.dto.PersonaCreateResponse;
import web.mvc.maju_back.persona.dto.PersonaDetailResponse;
import web.mvc.maju_back.persona.dto.PersonaDraftResponse;
import web.mvc.maju_back.persona.dto.PersonaDraftSummary;
import web.mvc.maju_back.persona.dto.PersonaPreviewRequest;
import web.mvc.maju_back.persona.dto.PersonaPreviewResponse;
import web.mvc.maju_back.persona.dto.PersonaSummaryResponse;
import web.mvc.maju_back.persona.dto.PersonaUpdateRequest;
import web.mvc.maju_back.persona.service.PersonaPreviewService;
import web.mvc.maju_back.persona.service.PersonaService;

@RestController
@RequestMapping("/api/personas")
@RequiredArgsConstructor
public class PersonaController {

    private final PersonaService personaService;
    private final PersonaPreviewService personaPreviewService;

    /** 회원 ID는 요청 본문이 아니라 위조할 수 없는 토큰에서 꺼내고, 생성된 페르소나 주소를 Location으로 알려준다. */
    @PostMapping
    public ResponseEntity<PersonaCreateResponse> createPersona(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PersonaCreateRequest request
    ) {
        PersonaCreateResponse response = personaService.createPersona(Long.valueOf(jwt.getSubject()), request);
        return ResponseEntity.created(URI.create("/api/personas/drafts/" + response.personaId())).body(response);
    }

    /** 로그인한 회원의 페르소나 목록을 돌려준다. 회원 ID는 위조할 수 없는 토큰에서 꺼낸다. */
    @GetMapping
    public ResponseEntity<List<PersonaSummaryResponse>> getPersonas(@AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok(personaService.getPersonas(Long.valueOf(jwt.getSubject())));
    }

    @GetMapping("/count")
    public PersonaCountResponse countPersonas(@AuthenticationPrincipal Jwt jwt) {
        return new PersonaCountResponse(personaService.countPersonas(Long.valueOf(jwt.getSubject())));
    }

    /** 로그인한 회원의 페르소나 한 개를 돌려준다. 프로필 미리보기와 상세 화면이 함께 쓴다. */
    @GetMapping("/{personaId}")
    public ResponseEntity<PersonaDetailResponse> getPersona(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("personaId") Long personaId
    ) {
        return ResponseEntity.ok(personaService.getPersona(Long.valueOf(jwt.getSubject()), personaId));
    }

    /** 설정 화면에서 바꾼 항목만 받아 고치고, 고친 뒤의 설정을 돌려준다. 화면이 다시 조회하지 않아도 된다. */
    @PatchMapping("/{personaId}")
    public ResponseEntity<PersonaDetailResponse> updatePersona(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("personaId") Long personaId,
            @Valid @RequestBody PersonaUpdateRequest request
    ) {
        return ResponseEntity.ok(personaService.updatePersona(Long.valueOf(jwt.getSubject()), personaId, request));
    }

    /** 페르소나를 지우고 204로 답한다. 남의 것이나 이미 지운 것이면 404가 된다. */
    @DeleteMapping("/{personaId}")
    public ResponseEntity<Void> deletePersona(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("personaId") Long personaId
    ) {
        personaService.deletePersona(Long.valueOf(jwt.getSubject()), personaId);
        return ResponseEntity.noContent().build();
    }

    /** 계속 이용할 페르소나를 고른다. 고르지 않은 것은 비활성화되고, 바뀐 목록을 돌려준다. */
    @PutMapping("/active")
    public List<PersonaSummaryResponse> selectActivePersonas(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PersonaActiveRequest request
    ) {
        return personaService.selectActivePersonas(Long.valueOf(jwt.getSubject()), request.personaIds());
    }

    /** 로그인한 회원의 초안 목록을 조회해 이어쓰기 화면에 선택지를 제공합니다. */
    @GetMapping("/drafts")
    public List<PersonaDraftSummary> getDrafts(@AuthenticationPrincipal Jwt jwt) {
        return personaService.getDrafts(Long.valueOf(jwt.getSubject()));
    }

    /** 선택한 초안의 저장 내용을 반환해 작성 화면의 입력값을 복원합니다. */
    @GetMapping("/drafts/{personaId}")
    public PersonaDraftResponse getDraft(@AuthenticationPrincipal Jwt jwt, @PathVariable("personaId") Long personaId) {
        return personaService.getDraft(Long.valueOf(jwt.getSubject()), personaId);
    }

    /**
     * 경로의 페르소나 ID로 기존 초안을 찾아 편집 화면의 입력 전체를 저장합니다.
     * 생략한 선택 입력은 비워집니다.
     */
    @PatchMapping("/drafts/{personaId}")
    public PersonaDraftResponse updateDraft(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("personaId") Long personaId,
            @Valid @RequestBody PersonaCreateRequest request
    ) {
        return personaService.updateDraft(Long.valueOf(jwt.getSubject()), personaId, request);
    }

    /** 저장하기 전에 말투를 확인할 예시 채팅을 만든다. "다시 생성" 버튼도 같은 요청을 다시 보내고, 피드백이 있으면 함께 보낸다. */
    @PostMapping("/drafts/{personaId}/preview")
    public PersonaPreviewResponse previewDraft(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable("personaId") Long personaId,
            @Valid @RequestBody(required = false) PersonaPreviewRequest request //본문 없이 보내도 된다
    ) {
        Long analysisJobId = null;
        String feedback = null;
        if (request != null) {
            analysisJobId = request.analysisJobId();
            feedback = request.feedback();
        }
        return personaPreviewService.preview(Long.valueOf(jwt.getSubject()), personaId, analysisJobId, feedback);
    }

    /** 최종 생성 요청을 받아 같은 페르소나 ID의 상태를 ACTIVE로 전환합니다. */
    @PostMapping("/drafts/{personaId}/activate")
    public PersonaDraftResponse activateDraft(
            @AuthenticationPrincipal Jwt jwt, @PathVariable("personaId") Long personaId
    ) {
        return personaService.activateDraft(Long.valueOf(jwt.getSubject()), personaId);
    }
}
