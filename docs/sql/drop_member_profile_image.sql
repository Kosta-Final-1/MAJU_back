-- 기존 회원의 이미지 키를 제거합니다. 필요한 키는 실행 전에 별도로 백업합니다.
ALTER TABLE public.members DROP COLUMN IF EXISTS profile_image_key;
