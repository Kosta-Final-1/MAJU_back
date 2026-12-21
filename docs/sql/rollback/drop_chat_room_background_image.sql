-- add_chat_room_background_image.sql을 되돌린다. 저장된 대화방 배경 연결이 모두 지워진다.
BEGIN;

ALTER TABLE public.chat_rooms DROP CONSTRAINT IF EXISTS fk_chat_rooms_background_image_id;
ALTER TABLE public.chat_rooms DROP COLUMN IF EXISTS background_image_id;

COMMIT;
