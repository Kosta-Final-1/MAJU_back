-- 기존 페르소나 테이블을 사용하는 DB에 애플리케이션 재시작 전 적용합니다.
-- 기존 생성·수정 경로는 선택한 카테고리 이름을 relationship_description에도 저장했습니다.
-- 관계·성격·말투를 담은 TEXT 컬럼은 보존하고 과거에 추가한 카테고리 참조만 제거합니다.
ALTER TABLE public.persona_info
    DROP COLUMN IF EXISTS category_id;

-- 기존 DB에서도 정리 작업이 만료 후보를 수정 시각 순서로 조회하도록 합니다.
CREATE INDEX IF NOT EXISTS idx_personas_draft_expiration ON public.personas (updated_at, id)
    WHERE status = 'DRAFT' AND deleted_at IS NULL;
