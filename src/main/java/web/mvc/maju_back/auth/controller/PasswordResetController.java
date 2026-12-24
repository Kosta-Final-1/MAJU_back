package web.mvc.maju_back.auth.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import web.mvc.maju_back.auth.service.PasswordResetService;
import web.mvc.maju_back.email.dto.EmailVerificationRequest;
import web.mvc.maju_back.email.dto.EmailVerificationResponse;
import web.mvc.maju_back.member.domain.MemberInputRules;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth/password-resets")
public class PasswordResetController {
    private final PasswordResetService service;

    @PostMapping
    public ResponseEntity<EmailVerificationResponse> issue(
            @Valid @RequestBody EmailVerificationRequest request, HttpServletRequest http) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(service.issue(request.email(), http.getRemoteAddr()));
    }

    @PostMapping("/confirm")
    public ResponseEntity<Void> confirm(@Valid @RequestBody ResetRequest request) {
        service.reset(request.email(), request.verificationId(), request.verificationCode(), request.newPassword());
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    public record ResetRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotNull UUID verificationId,
            @NotBlank @Pattern(regexp = "[0-9]{6}") String verificationCode,
            @NotBlank @Pattern(regexp = MemberInputRules.PASSWORD_PATTERN) String newPassword
    ) {
        public ResetRequest {
            email = MemberInputRules.normalizeEmail(email);
        }

        @Override
        public String toString() {
            return "ResetRequest[credentials withheld]";
        }
    }
}
