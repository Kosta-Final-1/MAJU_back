-- Redis 인증 세션 전환 확인 및 기존 백엔드 인스턴스 종료 후 수동으로 적용합니다.
-- 기존 SQL 세션을 사용하는 사용자는 재로그인이 필요합니다.
BEGIN;

DROP TABLE IF EXISTS public.login_sessions;

COMMIT;
