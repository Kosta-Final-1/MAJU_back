-- 기존 DB에 새 백엔드 배포 전에 적용합니다.
BEGIN;

ALTER TABLE public.persona_categories
    DROP CONSTRAINT ck_persona_categories_status,
    ADD CONSTRAINT ck_persona_categories_status
        CHECK (status IN ('PERSONALITY', 'RELATIONSHIP', 'SPEECH'));

INSERT INTO public.persona_categories (name, description, status)
SELECT seed.name, seed.description, seed.status
FROM (VALUES
    ('다정한', '따뜻하게 챙겨주는 성격', 'PERSONALITY'),
    ('담백한', '꾸밈없이 솔직한 성격', 'PERSONALITY'),
    ('반말', '편하게 말하기', 'SPEECH'),
    ('짧고 담백하게', '짧은 문장 위주', 'SPEECH')
) AS seed (name, description, status)
WHERE NOT EXISTS (
    SELECT 1
    FROM public.persona_categories AS existing
    WHERE existing.status = seed.status AND existing.name = seed.name
);

COMMIT;
