-- MAJU-159: 대화방 배경 이미지를 연결한다. NULL이면 기본 배경이다.
-- ddl-auto=validate라서 이 변경을 적용한 뒤에 백엔드를 배포해야 시작된다.
BEGIN;

ALTER TABLE public.chat_rooms
    ADD COLUMN background_image_id BIGINT;

ALTER TABLE public.chat_rooms
    ADD CONSTRAINT fk_chat_rooms_background_image_id
        FOREIGN KEY (background_image_id) REFERENCES public.images (id);

COMMIT;
