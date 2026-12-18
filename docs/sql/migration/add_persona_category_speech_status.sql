-- 예전에 자동으로 만들어진 제약에는 SPEECH가 없어 말투 카테고리를 넣을 수 없다.
-- 옛 제약을 지우고, 엔티티와 create 스크립트에 적힌 이름·조건으로 다시 건다.
BEGIN;

ALTER TABLE public.persona_categories
    DROP CONSTRAINT IF EXISTS persona_categories_status_check,
    DROP CONSTRAINT IF EXISTS ck_persona_categories_status;

ALTER TABLE public.persona_categories
    ADD CONSTRAINT ck_persona_categories_status
        CHECK (status IN ('PERSONALITY', 'RELATIONSHIP', 'SPEECH'));

COMMIT;
