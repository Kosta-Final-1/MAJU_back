package web.mvc.maju_back.member.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.dto.MemberResponse;
import web.mvc.maju_back.member.dto.MemberUpdateRequest;
import web.mvc.maju_back.member.service.MemberService;

@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;

    /** 인증된 토큰의 회원 ID로 본인 정보를 조회합니다. */
    @GetMapping("/me")
    public ResponseEntity<MemberResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
        return memberService.getMe(Long.valueOf(jwt.getSubject()))
                .map(member -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(member))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** 인증된 회원의 닉네임과 시간대 중 요청에 명시된 필드를 수정합니다. */
    @PatchMapping("/me")
    public ResponseEntity<MemberResponse> updateMe(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody MemberUpdateRequest request
    ) {
        return memberService.updateMe(Long.valueOf(jwt.getSubject()), request)
                .map(member -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(member))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** 인증된 토큰의 회원 ID로 본인 계정을 탈퇴합니다. */
    @DeleteMapping("/me")
    public ResponseEntity<Void> withdraw(@AuthenticationPrincipal Jwt jwt) {
        memberService.withdraw(Long.valueOf(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }
}
