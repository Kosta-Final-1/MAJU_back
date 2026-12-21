CREATE TABLE public.members (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    nickname VARCHAR(15) NOT NULL,
    birth_day DATE,
    role VARCHAR(255) NOT NULL DEFAULT 'USER',
    status VARCHAR(255) NOT NULL DEFAULT 'ACTIVE',
    create_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    update_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    delete_at TIMESTAMPTZ(6),
    CONSTRAINT members_role_check CHECK (role IN ('USER', 'ADMIN')),
    CONSTRAINT members_status_check CHECK (status IN ('ACTIVE', 'DRAWN')),
    CONSTRAINT ck_members_nickname_length CHECK (char_length(nickname) BETWEEN 2 AND 15)
);

CREATE UNIQUE INDEX uq_members_email ON public.members (email)
    WHERE status = 'ACTIVE' AND delete_at IS NULL;
