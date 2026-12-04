package web.mvc.maju_back.member.dto;

import java.time.Instant;

import web.mvc.maju_back.member.domain.Member;
import web.mvc.maju_back.member.domain.MemberRole;

public record MemberResponse(
        Long id,
        String email,
        String nickname,
        String profileImageKey,
        String timezone,
        MemberRole role,
        Instant createdAt,
        Instant updatedAt
) {

    public static MemberResponse from(Member member) {
        return new MemberResponse(
                member.getId(),
                member.getEmail(),
                member.getNickname(),
                member.getProfileImageKey(),
                member.getTimezone(),
                member.getRole(),
                member.getCreatedAt(),
                member.getUpdatedAt()
        );
    }
}
