-- members 테이블이 먼저 있어야 한다.
-- 푸시 알림을 받을 기기(브라우저)마다 FCM 토큰을 한 행으로 저장한다.
-- 같은 기기에서 다른 회원이 로그인하면 member_id만 바뀐다.
CREATE TABLE public.push_devices (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id BIGINT NOT NULL, -- 알림을 받을 회원
    token TEXT NOT NULL, -- FCM 등록 토큰
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6), -- 마지막 등록 시각

            CONSTRAINT fk_push_devices_member_id
            FOREIGN KEY (member_id) REFERENCES public.members (id),
            CONSTRAINT uq_push_devices_token UNIQUE (token)
);

CREATE INDEX idx_push_devices_member_id ON public.push_devices (member_id);