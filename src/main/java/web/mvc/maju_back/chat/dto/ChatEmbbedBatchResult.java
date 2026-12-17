package web.mvc.maju_back.chat.dto;

/** M-02 묶음 저장 한 번의 결과입니다. 저장한 묶음 수는 SAVED일 때만 0보다 큽니다. */
public record ChatEmbbedBatchResult(Long chatRoomId, ChatEmbbedSaveStatus status, int savedChunkCount) {

    /** 저장하지 않고 끝난 결과를 만듭니다. */
    public static ChatEmbbedBatchResult skipped(Long chatRoomId, ChatEmbbedSaveStatus status) {
        return new ChatEmbbedBatchResult(chatRoomId, status, 0);
    }
}
