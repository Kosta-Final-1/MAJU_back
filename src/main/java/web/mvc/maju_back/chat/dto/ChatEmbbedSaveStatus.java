package web.mvc.maju_back.chat.dto;

/** M-02 묶음 저장 한 번의 결과 종류입니다. 저장하지 않은 경우는 다음 실행에서 다시 시도합니다. */
public enum ChatEmbbedSaveStatus {
    /** 묶음을 저장했습니다. */
    SAVED,
    /** 묶을 만큼(20개) 쌓인 완료 대화가 없습니다. */
    NOTHING_TO_SAVE,
    /** 방이 없거나 삭제·비활성 상태라 저장하지 않았습니다. */
    ROOM_UNAVAILABLE,
    /** 임베딩하는 사이 다른 실행이 같은 구간을 먼저 저장했습니다. */
    ALREADY_SAVED,
    /** 임베딩하는 사이 원문 메시지가 바뀌어 저장하지 않았습니다. */
    SOURCE_CHANGED
}
