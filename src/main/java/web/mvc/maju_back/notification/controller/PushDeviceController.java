package web.mvc.maju_back.notification.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import web.mvc.maju_back.notification.dto.PushDeviceRegisterRequest;
import web.mvc.maju_back.notification.service.PushDeviceService;

@RestController
@RequestMapping("/api/push-devices")
@RequiredArgsConstructor
public class PushDeviceController {

    private final PushDeviceService pushDeviceService;

    /** 로그인한 회원의 기기를 푸시 알림 대상으로 등록한다. 돌려줄 내용이 없어서 204로 답한다. */
    @PostMapping
    public ResponseEntity<Void> register(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PushDeviceRegisterRequest request
    ) {
        // 회원은 요청 본문이 아니라 로그인 토큰(subject)으로만 정한다.
        pushDeviceService.register(Long.valueOf(jwt.getSubject()), request.token());
        return ResponseEntity.noContent().build();
    }

    /** 로그아웃하거나 알림을 끌 때 내 기기를 알림 대상에서 뺀다. */
    @DeleteMapping("/{token}")
    public ResponseEntity<Void> unregister(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String token
    ) {
        pushDeviceService.unregister(Long.valueOf(jwt.getSubject()), token);
        return ResponseEntity.noContent().build();
    }
}
