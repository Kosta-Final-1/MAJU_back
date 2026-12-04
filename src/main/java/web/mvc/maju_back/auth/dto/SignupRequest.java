package web.mvc.maju_back.auth.dto;

import java.util.Locale;

import org.hibernate.validator.constraints.CodePointLength;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record SignupRequest(
        @NotBlank @Email @Size(max = 255) String email,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9]{4,30}") String password,
        @NotBlank @CodePointLength(min = 4, max = 15) String nickname,
        @NotBlank @Size(max = 255) String timezone
) {

    public SignupRequest {
        if (email != null) {
            email = email.strip().toLowerCase(Locale.ROOT);
        }
    }

    @Override
    public String toString() {
        return "SignupRequest[credentials withheld]";
    }
}
