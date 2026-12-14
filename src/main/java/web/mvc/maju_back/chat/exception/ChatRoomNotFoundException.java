package web.mvc.maju_back.chat.exception;

/**
 * 접근할 수 있는 채팅방이 없을 때 404로 응답하는 예외입니다.
 * 남의 방이나 삭제·비활성 방도 같은 예외로 처리해 방의 존재 여부를 숨깁니다.
 */

public class ChatRoomNotFoundException extends RuntimeException {
}
