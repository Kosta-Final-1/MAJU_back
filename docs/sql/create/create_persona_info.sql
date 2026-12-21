CREATE TABLE public.persona_info (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(30) NOT NULL,
    user_call_name VARCHAR(30) NOT NULL,
    relationship_description TEXT NOT NULL,
    personality_description TEXT,
    speech_style TEXT,
    background_rules TEXT,

    CONSTRAINT ck_persona_info_name_length
        CHECK (char_length(name) BETWEEN 1 AND 30),
    CONSTRAINT ck_persona_info_user_call_name_length
        CHECK (char_length(user_call_name) BETWEEN 1 AND 30)
);
