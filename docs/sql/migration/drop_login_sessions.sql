-- revoke_legacy_login_sessions.sql 적용, Redis 전환 검증 및 롤백 기간 종료 후 수동으로 적용합니다.
-- 구버전 백엔드의 요청 처리가 완전히 종료된 상태에서 실행합니다.
BEGIN;

DO $$
BEGIN
    IF to_regclass('public.login_sessions') IS NOT NULL THEN
        LOCK TABLE public.login_sessions IN ACCESS EXCLUSIVE MODE;

        IF EXISTS (SELECT 1 FROM public.login_sessions WHERE revoked_at IS NULL) THEN
            RAISE EXCEPTION 'Revoke legacy login sessions before dropping the table';
        END IF;
    END IF;
END $$;

DROP TABLE IF EXISTS public.login_sessions;

COMMIT;
