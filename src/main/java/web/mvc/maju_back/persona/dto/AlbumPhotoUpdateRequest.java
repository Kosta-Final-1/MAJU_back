package web.mvc.maju_back.persona.dto;

import jakarta.validation.constraints.Size;

// 앨범 사진 이야기 바꾸기. null이나 빈 글자면 이야기를 지운다.
public record AlbumPhotoUpdateRequest(@Size(max = 255) String caption) {
}
