BEGIN;

CREATE TABLE public.login_sessions (
    id UUID PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES public.members (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ(6) NOT NULL,
    expires_at TIMESTAMPTZ(6) NOT NULL,
    revoked_at TIMESTAMPTZ(6)
);

CREATE INDEX idx_login_sessions_member_id ON public.login_sessions (member_id);

COMMIT;
