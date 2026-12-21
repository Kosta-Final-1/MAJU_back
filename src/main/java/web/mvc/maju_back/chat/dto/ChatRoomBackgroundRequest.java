package web.mvc.maju_back.chat.dto;

import jakarta.validation.constraints.Pattern;

// 대화방 배경 연결 요청. imageId는 POST /api/images로 받은 번호를 문자열로 보내며, null이면 기본 배경으로 돌아간다.
public record ChatRoomBackgroundRequest(@Pattern(regexp = "[1-9][0-9]{0,17}") String imageId) {

    /** 기본 배경이면 null입니다. */
    public Long imageIdValue() {
        return imageId == null ? null : Long.valueOf(imageId);
    }
}
