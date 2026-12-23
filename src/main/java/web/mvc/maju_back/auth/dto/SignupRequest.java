package web.mvc.maju_back.auth.dto;

import org.hibernate.validator.constraints.CodePointLength;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import web.mvc.maju_back.member.domain.MemberInputRules;

public record SignupRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Pattern(regexp = MemberInputRules.PASSWORD_PATTERN) String password,
        @NotBlank @CodePointLength(min = MemberInputRules.MIN_NICKNAME_LENGTH, max = MemberInputRules.MAX_NICKNAME_LENGTH)
        String nickname,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{43}") String verificationToken
) {

    /** 중복 검사와 저장 전에 이메일을 정규화합니다. */
    public SignupRequest {
        email = MemberInputRules.normalizeEmail(email);
    }

    @Override
    public String toString() {
        return "SignupRequest[credentials withheld]";
    }
}
