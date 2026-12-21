package web.mvc.maju_back.chat.dto;

// 메시지 전송 요청. TEXT는 content가 필요하고, IMAGE는 추억 앨범 사진 번호 imageId(문자열)가 필요하다. IMAGE의 content는 함께 보낸 말(선택)
public record ChatMessageSendRequest(String clientRequestId, String messageType, String content, String imageId) {

    /** 글 메시지만 보낼 때 쓰는 생성자입니다. */
    public ChatMessageSendRequest(String clientRequestId, String messageType, String content) {
        this(clientRequestId, messageType, content, null);
    }
}
