-- images.id가 BIGINT인 기존 DB에 애플리케이션 재시작 전 적용합니다.
BEGIN;

LOCK TABLE public.personas IN ACCESS EXCLUSIVE MODE;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'personas'
          AND column_name = 'image_id' AND data_type = 'uuid'
    ) THEN
        -- UUID와 숫자 PK의 대응 관계가 없으므로 기존 이미지 참조가 있으면 변환을 중단합니다.
        IF EXISTS (SELECT 1 FROM public.personas WHERE image_id IS NOT NULL) THEN
            RAISE EXCEPTION 'Existing persona image UUIDs require a mapping to images.id before migration';
        END IF;

        ALTER TABLE public.personas DROP CONSTRAINT IF EXISTS fk_personas_image_id;
        ALTER TABLE public.personas ALTER COLUMN image_id TYPE BIGINT USING NULL::BIGINT;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conrelid = 'public.personas'::regclass AND conname = 'fk_personas_image_id'
    ) THEN
        ALTER TABLE public.personas ADD CONSTRAINT fk_personas_image_id
            FOREIGN KEY (image_id) REFERENCES public.images (id);
    END IF;
END $$;

COMMIT;
