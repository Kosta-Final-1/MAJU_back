-- chat_messages 테이블이 먼저 있어야 한다.
-- A-13(재생성)·A-15(피드백)에서 만든 답변 후보를 저장한다. 컬럼 철자(create_at)는 ERD 그대로 쓴다.
CREATE TABLE public.sample_feedback_message (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    chat_message_id BIGINT NOT NULL REFERENCES public.chat_messages (id), -- 원본 답변
    content TEXT NOT NULL, -- 후보 내용
    reason TEXT NOT NULL, -- 원본과 무엇이 달라졌는지
    create_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 원본 답변별 후보 조회용
CREATE INDEX idx_sample_feedback_message_chat_message_id
    ON public.sample_feedback_message (chat_message_id, id);
