-- 세션 테이블 삭제 이후 SQL 기반 백엔드로 롤백할 때에만 수동으로 적용합니다.
-- 이전 세션 데이터는 복원하지 않고 빈 테이블을 생성합니다.
BEGIN;

CREATE TABLE IF NOT EXISTS public.login_sessions (
    id UUID PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES public.members (id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ(6) NOT NULL,
    expires_at TIMESTAMPTZ(6) NOT NULL,
    revoked_at TIMESTAMPTZ(6)
);

CREATE INDEX IF NOT EXISTS idx_login_sessions_member_id ON public.login_sessions (member_id);

COMMIT;
