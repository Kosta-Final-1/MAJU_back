-- 1. 기억글 한 개 (MemoryInfo)
CREATE TABLE public.memory_info (
                                    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                    member_id  BIGINT NOT NULL REFERENCES public.members (id),   -- 누구의 기억인지
                                    title      VARCHAR(255) NOT NULL,                            -- 제목 (필수)
                                    content    VARCHAR(255),                                     -- 내용 (없어도 됨)
                                    deleted_at TIMESTAMPTZ(6),                                   -- 값이 있으면 삭제된 것
                                    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 2. 기억에 붙은 카테고리 (memoryCategories)
CREATE TABLE public.memory_categories (
                                          memory_info_id BIGINT NOT NULL REFERENCES public.memory_info (id),
                                          name           VARCHAR(255) NOT NULL,
                                          PRIMARY KEY (memory_info_id, name)   -- 한 기억에 같은 카테고리는 한 번만
);

-- 3. 정확한 날짜 (ExactMemory)
CREATE TABLE public.exact_memory (
                                     id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                     persona_id     BIGINT REFERENCES public.personas (id),        -- NULL이면 모든 페르소나
                                     memory_info_id BIGINT NOT NULL REFERENCES public.memory_info (id),
                                     memory_subject VARCHAR(255) NOT NULL,                         -- USER 또는 PERSONA
                                     exact_date     DATE NOT NULL                                  -- 2026-03-01
);

-- 4. 대략적인 날짜 (ApproxMemory)
CREATE TABLE public.approx_memory (
                                      id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
                                      persona_id     BIGINT REFERENCES public.personas (id),
                                      memory_info_id BIGINT NOT NULL REFERENCES public.memory_info (id),
                                      memory_subject VARCHAR(255) NOT NULL,
                                      approx_date    VARCHAR(255) NOT NULL                          -- "오래전 봄 언젠가"
);