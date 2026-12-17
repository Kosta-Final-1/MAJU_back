package web.mvc.maju_back.member.dto;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;

import com.fasterxml.jackson.annotation.JsonCreator;
import org.hibernate.validator.constraints.CodePointLength;

import tools.jackson.databind.JsonNode;
import web.mvc.maju_back.member.domain.MemberInputRules;

public record MemberUpdateRequest(
        @CodePointLength(min = MemberInputRules.MIN_NICKNAME_LENGTH, max = MemberInputRules.MAX_NICKNAME_LENGTH)
        String nickname,
        LocalDate birthday
) {
    private static final ZoneId PROFILE_ZONE = ZoneId.of("Asia/Seoul");

    @JsonCreator(mode = JsonCreator.Mode.DELEGATING)
    public static MemberUpdateRequest from(JsonNode body) {
        if (body == null || !body.isObject()) {
            throw new IllegalArgumentException("Provide a profile update object");
        }
        JsonNode nickname = body.get("nickname");
        JsonNode birthday = body.get("birthday");
        int knownFields = (nickname == null ? 0 : 1) + (birthday == null ? 0 : 1);
        if (knownFields == 0 || body.size() != knownFields) {
            throw new IllegalArgumentException("Provide nickname or birthday");
        }
        if (nickname != null && (!nickname.isTextual() || nickname.asText().isBlank())) {
            throw new IllegalArgumentException("Provide a non-blank nickname");
        }
        return new MemberUpdateRequest(
                nickname == null ? null : nickname.asText(),
                birthday == null ? null : parseBirthday(birthday)
        );
    }

    private static LocalDate parseBirthday(JsonNode birthday) {
        if (!birthday.isTextual() || !birthday.asText().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new IllegalArgumentException("Provide a birthday in YYYY-MM-DD format");
        }
        LocalDate date;
        try {
            date = LocalDate.parse(birthday.asText());
        } catch (DateTimeParseException exception) {
            throw new IllegalArgumentException("Provide a valid birthday", exception);
        }
        if (date.getYear() == 0 || date.isAfter(LocalDate.now(PROFILE_ZONE))) {
            throw new IllegalArgumentException("Provide a valid birthday on or before today");
        }
        return date;
    }
}
