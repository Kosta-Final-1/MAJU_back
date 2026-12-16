package web.mvc.maju_back.member.controller;

import java.util.Optional;
import java.util.UUID;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.common.api.ApiError;
import web.mvc.maju_back.member.dto.MemberPasswordChangeRequest;
import web.mvc.maju_back.member.dto.MemberResponse;
import web.mvc.maju_back.member.dto.MemberUpdateRequest;
import web.mvc.maju_back.member.service.MemberService;
import web.mvc.maju_back.security.JwtTokenService;

@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    /** 인증된 토큰의 회원 ID로 본인 정보를 조회합니다. */
    @GetMapping("/me")
    public ResponseEntity<MemberResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
        return profileResponse(memberService.getMe(Long.valueOf(jwt.getSubject())));
    }

    /** 인증된 회원의 닉네임을 수정합니다. */
    @PatchMapping("/me")
    public ResponseEntity<MemberResponse> updateMe(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody MemberUpdateRequest request
    ) {
        return profileResponse(memberService.updateMe(Long.valueOf(jwt.getSubject()), request));
    }

    /** 비밀번호 변경을 확정하고 현재 세션을 제외한 다른 세션을 폐기합니다. */
    @PatchMapping("/me/password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody MemberPasswordChangeRequest request
    ) {
        UUID sessionId = UUID.fromString(jwt.getClaimAsString(JwtTokenService.SESSION_ID_CLAIM));
        memberService.changePassword(Long.valueOf(jwt.getSubject()), sessionId, request);
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(BadCredentialsException.class)
    public ResponseEntity<ApiError> handleIncorrectCurrentPassword() {
        return ResponseEntity.badRequest()
                .body(ApiError.of("INVALID_CURRENT_PASSWORD", "현재 비밀번호를 확인해 주세요."));
    }

    /** 인증된 토큰의 회원 ID로 본인 계정을 탈퇴합니다. */
    @DeleteMapping("/me")
    public ResponseEntity<Void> withdraw(@AuthenticationPrincipal Jwt jwt) {
        memberService.withdraw(Long.valueOf(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<MemberResponse> profileResponse(Optional<MemberResponse> profile) {
        return profile.map(member -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(member))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
