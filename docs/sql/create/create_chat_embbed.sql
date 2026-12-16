-- chat_rooms 테이블과 pgvector 확장(CREATE EXTENSION vector)이 먼저 있어야 한다.
-- 대화 묶음(완료 메시지 약 20개)의 임베딩 벡터를 저장한다. 원문은 저장하지 않고 메시지 범위로 다시 조회한다.
-- 컬럼 철자는 ERD 그대로 쓰고, 메시지 범위는 chat_messages.id와 맞춰 BIGINT로 한다(2026-12-16 결정).
CREATE TABLE public.chat_embbed (
    id INT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    chat_rooms_id BIGINT NOT NULL,
    embbed vector(1024) NOT NULL,
    start_messege_id BIGINT NOT NULL,
    end_messege_id BIGINT NOT NULL,

    CONSTRAINT fk_chat_embbed_chat_rooms_id
        FOREIGN KEY (chat_rooms_id) REFERENCES public.chat_rooms (id),
    CONSTRAINT ck_chat_embbed_message_range
        CHECK (start_messege_id > 0 AND start_messege_id <= end_messege_id)
);

-- 방별 묶음 조회·검색용. 한 방 안에서만 검색하므로 처음에는 HNSW 대신 방 번호 색인만 둔다.
CREATE INDEX idx_chat_embbed_chat_rooms_id
    ON public.chat_embbed (chat_rooms_id, start_messege_id);
