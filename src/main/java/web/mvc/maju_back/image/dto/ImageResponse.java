package web.mvc.maju_back.image.dto;

import java.time.Instant;
import java.util.UUID;

import web.mvc.maju_back.image.domain.Image;

public record ImageResponse(UUID id, Instant createdAt, Instant updatedAt) {

    /** 내부 저장 키를 제외한 이미지 정보를 반환합니다. */
    public static ImageResponse from(Image image) {
        return new ImageResponse(image.getId(), image.getCreatedAt(), image.getUpdatedAt());
    }
}
