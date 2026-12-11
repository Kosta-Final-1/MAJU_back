-- 기존 페르소나 테이블을 사용하는 DB에 애플리케이션 재시작 전 적용합니다.
-- 기존 상세정보의 관계 설명을 보존하면서 새로 선택하는 카테고리의 ID를 저장합니다.
ALTER TABLE public.persona_info
    ADD COLUMN IF NOT EXISTS category_id BIGINT REFERENCES public.persona_categories (id) ON DELETE SET NULL;

-- 기존 DB에서도 정리 작업이 만료 후보를 수정 시각 순서로 조회하도록 합니다.
CREATE INDEX IF NOT EXISTS idx_personas_draft_expiration ON public.personas (updated_at, id)
    WHERE status = 'DRAFT' AND deleted_at IS NULL;
