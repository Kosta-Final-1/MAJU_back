CREATE TABLE public.kakao_analysis_jobs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES public.members (id),
    persona_id BIGINT NOT NULL REFERENCES public.personas (id),
    status VARCHAR(255) NOT NULL DEFAULT 'PENDING',
    speaker_name VARCHAR(255) NOT NULL,
    result_json JSONB,
    selected_result_json JSONB,
    error_code VARCHAR(255),
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_kakao_analysis_jobs_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'APPLIED'))
);
CREATE INDEX idx_kakao_analysis_jobs_persona_id ON public.kakao_analysis_jobs (persona_id);