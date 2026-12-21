package web.mvc.maju_back.persona.dto;

import jakarta.validation.constraints.Positive;

// 페르소나 프로필 사진 연결 요청. imageId는 POST /api/images로 받은 번호이며, null이면 사진을 지운다.
public record PersonaImageRequest(@Positive Long imageId) {
}
