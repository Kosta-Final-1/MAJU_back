-- 기존 DB에 새 백엔드 배포 전에 적용합니다.
BEGIN;

ALTER TABLE public.members
    DROP CONSTRAINT IF EXISTS uq_members_email,
    DROP CONSTRAINT IF EXISTS members_email_key;

CREATE UNIQUE INDEX IF NOT EXISTS uq_members_email ON public.members (email)
    WHERE status = 'ACTIVE' AND delete_at IS NULL;

COMMIT;
