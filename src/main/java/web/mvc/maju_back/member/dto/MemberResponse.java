package web.mvc.maju_back.member.dto;

import java.time.Instant;
import java.time.LocalDate;

import com.fasterxml.jackson.annotation.JsonFormat;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberRole;

public record MemberResponse(
        Long id,
        String email,
        String nickname,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "uuuu-MM-dd")
        LocalDate birthday,
        MemberRole role,
        Instant createdAt,
        Instant updatedAt
) {

    /** API 공개 필드만 회원 응답으로 변환합니다. */
    public static MemberResponse from(Member member) {
        return new MemberResponse(
                member.getId(),
                member.getEmail(),
                member.getNickname(),
                member.getBirthday(),
                member.getRole(),
                member.getCreatedAt(),
                member.getUpdatedAt()
        );
    }
}
