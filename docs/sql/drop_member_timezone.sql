-- 기존 회원의 시간대 값을 제거합니다.
ALTER TABLE public.members DROP COLUMN IF EXISTS timezone;
