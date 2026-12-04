CREATE TABLE public.members (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    nickname VARCHAR(15) NOT NULL,
    profile_image_key VARCHAR(255),
    timezone VARCHAR(255) NOT NULL,
    role VARCHAR(255) NOT NULL DEFAULT 'USER',
    status VARCHAR(255) NOT NULL DEFAULT 'ACTIVE',
    deleted_at TIMESTAMPTZ(6),
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_members_email UNIQUE (email),
    CONSTRAINT members_role_check CHECK (role = 'USER'),
    CONSTRAINT members_status_check CHECK (status IN ('ACTIVE', 'WITHDRAWN')),
    CONSTRAINT ck_members_nickname_length
        CHECK (char_length(nickname) BETWEEN 4 AND 15)
);