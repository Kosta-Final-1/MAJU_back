-- chat_messages, sample_feedback_message 테이블이 먼저 있어야 한다.
-- 원본 답변마다 현재 선택된 후보를 한 행으로 관리한다. 원본을 쓰는 중이면 행이 없다.
CREATE TABLE public.select_feedback (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    feedback_message_id BIGINT NOT NULL REFERENCES public.sample_feedback_message (id), -- 선택된 후보
    message_id BIGINT NOT NULL REFERENCES public.chat_messages (id), -- 원본 답변
    comment TEXT NOT NULL, -- 선택 사유
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uk_select_feedback_message_id UNIQUE (message_id)
);
