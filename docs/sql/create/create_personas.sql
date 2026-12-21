-- persona_categories, persona_info, images, members 테이블이 먼저 있어야 한다.
CREATE TABLE public.personas (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id BIGINT NOT NULL,
    persona_info_id BIGINT NOT NULL,
    image_id BIGINT,
    status VARCHAR(255) NOT NULL DEFAULT 'DRAFT',
    deleted_at TIMESTAMPTZ(6),
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_personas_member_id
        FOREIGN KEY (member_id) REFERENCES public.members (id),
    CONSTRAINT fk_personas_persona_info_id
        FOREIGN KEY (persona_info_id) REFERENCES public.persona_info (id),
    CONSTRAINT fk_personas_image_id
        FOREIGN KEY (image_id) REFERENCES public.images (id),
    CONSTRAINT uq_personas_persona_info_id UNIQUE (persona_info_id),
    CONSTRAINT ck_personas_status
        CHECK (status IN ('DRAFT', 'ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_personas_member_id ON public.personas (member_id);
-- 정리 작업이 미삭제 DRAFT를 수정 시각이 오래된 순서로 찾도록 돕는 부분 인덱스입니다.
CREATE INDEX idx_personas_draft_expiration ON public.personas (updated_at, id)
    WHERE status = 'DRAFT' AND deleted_at IS NULL;
