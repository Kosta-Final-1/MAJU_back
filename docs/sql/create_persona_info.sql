CREATE TABLE public.persona_info (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(30) NOT NULL,
    user_call_name VARCHAR(30) NOT NULL,
    relationship_description TEXT NOT NULL,
    -- 이어쓰기에서 선택한 카테고리를 복원합니다. 카테고리가 삭제돼도 관계 설명은 유지합니다.
    category_id BIGINT REFERENCES public.persona_categories (id) ON DELETE SET NULL,
    personality_description TEXT,
    speech_style TEXT,
    background_rules TEXT,

    CONSTRAINT ck_persona_info_name_length
        CHECK (char_length(name) BETWEEN 1 AND 30),
    CONSTRAINT ck_persona_info_user_call_name_length
        CHECK (char_length(user_call_name) BETWEEN 1 AND 30)
);
