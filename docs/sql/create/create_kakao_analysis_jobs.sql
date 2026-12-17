CREATE TABLE public.kakao_analysis_jobs (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES public.members (id),
    status VARCHAR(255) NOT NULL DEFAULT 'PENDING',
    speaker_name VARCHAR(255) NOT NULL,
    result_json JSONB,
    error_code VARCHAR(255),
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT ck_kakao_analysis_jobs_status
        CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED'))
);
CREATE INDEX idx_kakao_analysis_jobs_member_id ON public.kakao_analysis_jobs (member_id);
