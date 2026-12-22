package web.mvc.maju_back.persona.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

// 추억 앨범에 사진 넣기. imageId는 POST /api/images로 받은 번호, caption은 사진 이야기(선택, 255자)
public record AlbumPhotoCreateRequest(
        @NotNull @Positive Long imageId,
        @Size(max = 255) String caption
) {
}
