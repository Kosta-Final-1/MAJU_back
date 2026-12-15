package web.mvc.maju_back.memory.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import web.mvc.maju_back.memory.dto.MemoryDetailResponse;
import web.mvc.maju_back.memory.dto.MemorySummaryResponse;
import web.mvc.maju_back.memory.dto.MemoryUpdateRequest;
import web.mvc.maju_back.memory.dto.MemoryUpdateResponse;
import web.mvc.maju_back.memory.dto.MyMemoryCreateRequest;
import web.mvc.maju_back.memory.dto.MyMemoryCreateResponse;
import web.mvc.maju_back.memory.dto.PersonaMemoryCreateRequest;
import web.mvc.maju_back.memory.dto.PersonaMemoryCreateResponse;
import web.mvc.maju_back.memory.service.MemoryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.List;

@RestController
@RequestMapping("/api/memories")
@RequiredArgsConstructor
public class MemoryController {
    private final MemoryService memoryService;

    //나에 대한 기억 저장
    @PostMapping("/me")
    public ResponseEntity<MyMemoryCreateResponse> createMyMemory(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody MyMemoryCreateRequest myMemoryCreateRequest
    ){
        //로그인한 회원의 id를 토큰에서 꺼내기
        var memberId = Long.valueOf(jwt.getSubject());
        var response = memoryService.createMyMemory(memberId, myMemoryCreateRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    //페르소나에 대한 기억 저장
    @PostMapping("/personas/{personaId}")
    public ResponseEntity<PersonaMemoryCreateResponse> createPersonaMemory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long personaId,
            @Valid @RequestBody PersonaMemoryCreateRequest personaMemoryCreateRequest
     ){
        var memberId = Long.valueOf(jwt.getSubject());
        var response = memoryService.createPersonaMemory(memberId, personaId, personaMemoryCreateRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);

    }

    //나에 대한 기억 목록 조회
    @GetMapping("/me")
    public ResponseEntity<List<MemorySummaryResponse>> getMyMemories(@AuthenticationPrincipal Jwt jwt) {
        Long memberId = Long.valueOf(jwt.getSubject());
        return ResponseEntity.ok(memoryService.getMyMemories(memberId));
    }

    //페르소나에 대한 기억 목록 조회
    @GetMapping("/personas/{personaId}")
    public ResponseEntity<List<MemorySummaryResponse>> getPersonaMemories(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long personaId
    ) {
        Long memberId = Long.valueOf(jwt.getSubject());
        return ResponseEntity.ok(memoryService.getPersonaMemories(memberId, personaId));
    }

    //기억 상세 조회 (나에 대한 기억, 페르소나에 대한 기억 공통)
    @GetMapping("/{memoryId}")
    public ResponseEntity<MemoryDetailResponse> getMemory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long memoryId
    ) {
        Long memberId = Long.valueOf(jwt.getSubject());
        return ResponseEntity.ok(memoryService.getMemory(memberId, memoryId));
    }

    //기억 수정 (나에 대한 기억, 페르소나에 대한 기억 공통)
    @PatchMapping("/{memoryId}")
    public ResponseEntity<MemoryUpdateResponse> updateMemory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long memoryId,
            @Valid @RequestBody MemoryUpdateRequest memoryUpdateRequest
    ) {
        Long memberId = Long.valueOf(jwt.getSubject());
        return ResponseEntity.ok(memoryService.updateMemory(memberId, memoryId, memoryUpdateRequest));
    }

    //기억 삭제 (나에 대한 기억, 페르소나에 대한 기억 공통)
    @DeleteMapping("/{memoryId}")
    public ResponseEntity<Void> deleteMemory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long memoryId
    ) {
        Long memberId = Long.valueOf(jwt.getSubject());
        memoryService.deleteMemory(memberId, memoryId);
        return ResponseEntity.noContent().build();
    }
}
