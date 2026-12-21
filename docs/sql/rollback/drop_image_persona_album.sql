-- add_image_persona_album.sql을 되돌린다. 앨범 연결이 모두 지워진다(사진 자체는 남는다).
BEGIN;

DROP INDEX IF EXISTS public.idx_images_persona_id;
ALTER TABLE public.images DROP CONSTRAINT IF EXISTS fk_images_persona_id;
ALTER TABLE public.images DROP COLUMN IF EXISTS persona_id;

COMMIT;
