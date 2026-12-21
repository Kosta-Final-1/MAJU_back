-- MAJU-174: 추억 앨범. persona_id가 있는 images 행이 그 페르소나의 앨범 사진이다. 사진 이야기는 기존 caption 칸을 쓴다.
-- 프로필 사진·대화방 배경 사진은 persona_id가 NULL이다.
-- ddl-auto=validate라서 이 변경을 적용한 뒤에 백엔드를 배포해야 시작된다.
BEGIN;

ALTER TABLE public.images
    ADD COLUMN persona_id BIGINT;

ALTER TABLE public.images
    ADD CONSTRAINT fk_images_persona_id
        FOREIGN KEY (persona_id) REFERENCES public.personas (id);

CREATE INDEX idx_images_persona_id ON public.images (persona_id);

COMMIT;
