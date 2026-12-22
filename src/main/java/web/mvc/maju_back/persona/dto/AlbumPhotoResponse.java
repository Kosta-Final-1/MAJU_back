package web.mvc.maju_back.persona.dto;

import java.time.Instant;

import web.mvc.maju_back.image.domain.Image;

// 추억 앨범 사진 한 장. 사진 파일은 GET /api/images/{imageId}로 받는다. caption은 사진 이야기(없으면 null)
public record AlbumPhotoResponse(Long imageId, String caption, Instant createdAt, Instant updatedAt) {

    public static AlbumPhotoResponse from(Image image) {
        return new AlbumPhotoResponse(image.getId(), image.getCaption(), image.getCreatedAt(), image.getUpdatedAt());
    }
}
