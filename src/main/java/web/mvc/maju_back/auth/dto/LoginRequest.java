package web.mvc.maju_back.auth.dto;

import java.util.Locale;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

public record LoginRequest(
        @NotBlank @Email @Size(max = 255) String id,
        @NotBlank @Pattern(regexp = "[A-Za-z0-9]{4,30}") String password
) {

    public LoginRequest {
        if (id != null) {
            id = id.strip().toLowerCase(Locale.ROOT);
        }
    }

    @JsonCreator
    public static LoginRequest from(
            @JsonProperty("id") JsonNode id,
            @JsonProperty("password") JsonNode password
    ) {
        return new LoginRequest(textValue(id), textValue(password));
    }

    private static String textValue(JsonNode node) {
        return node != null && node.isTextual() ? node.asText() : null;
    }

    @Override
    public String toString() {
        return "LoginRequest[credentials withheld]";
    }
}
