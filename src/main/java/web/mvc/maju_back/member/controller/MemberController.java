package web.mvc.maju_back.member.controller;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import web.mvc.maju_back.member.dto.MemberResponse;
import web.mvc.maju_back.member.dto.MemberUpdateRequest;
import web.mvc.maju_back.member.image.MemberProfileImageService;
import web.mvc.maju_back.member.service.MemberService;

@RestController
@RequestMapping("/api/members")
@RequiredArgsConstructor
public class MemberController {

    private final MemberService memberService;
    private final MemberProfileImageService profileImageService;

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

    /** 인증된 회원의 프로필 이미지를 업로드하거나 교체합니다. */
    @PutMapping(path = "/me/profile-image", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<MemberResponse> replaceProfileImage(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart("file") MultipartFile file
    ) {
        return profileImageService.replace(Long.valueOf(jwt.getSubject()), file)
                .map(member -> ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(member))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** 인증된 회원의 현재 프로필 이미지를 PNG 형식으로 반환합니다. */
    @GetMapping(path = "/me/profile-image", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> getProfileImage(@AuthenticationPrincipal Jwt jwt) {
        return profileImageService.read(Long.valueOf(jwt.getSubject()))
                .map(image -> ResponseEntity.ok().cacheControl(CacheControl.noStore())
                        .contentType(MediaType.IMAGE_PNG).body(image))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    /** 인증된 토큰의 회원 ID로 본인 계정을 탈퇴합니다. */
    @DeleteMapping("/me")
    public ResponseEntity<Void> withdraw(@AuthenticationPrincipal Jwt jwt) {
        memberService.withdraw(Long.valueOf(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }
}
