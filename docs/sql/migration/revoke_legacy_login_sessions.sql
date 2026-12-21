-- 모든 구버전 백엔드의 요청 처리를 종료한 뒤 Redis 기반 백엔드를 공개하기 전에 적용합니다.
-- 롤백으로 SQL 기반 백엔드를 다시 공개하기 전에도 실행합니다.
BEGIN;

LOCK TABLE public.login_sessions IN SHARE ROW EXCLUSIVE MODE;

UPDATE public.login_sessions
SET revoked_at = CURRENT_TIMESTAMP
WHERE revoked_at IS NULL;

COMMIT;
