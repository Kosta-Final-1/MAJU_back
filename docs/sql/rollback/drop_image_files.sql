-- add_image_files.sql을 되돌린다. 저장된 이미지 바이트가 모두 지워진다.
BEGIN;

DROP TABLE IF EXISTS public.image_files;

COMMIT;
