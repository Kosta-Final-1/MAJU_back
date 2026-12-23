-- members, personas 테이블이 먼저 있어야 한다.
-- 페르소나 이름으로 자동 발송한 알림을 한 건씩 기록한다.
-- 보내기 전에 행을 먼저 넣고(sent_at 비어 있음), FCM 발송에 성공하면 sent_at을 채운다.
-- sent_at이 비어 있는 행은 아직 못 보낸 알림이라 다음 실행 때 다시 보낸다.
CREATE TABLE public.notification_deliveries (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id BIGINT NOT NULL, -- 알림을 받는 회원
    persona_id BIGINT NOT NULL, -- 알림을 보내는 페르소나
    occasion_key VARCHAR(100) NOT NULL, -- 보내는 이유. 예: MEMORY:{memory_info_id}, HOLIDAY:CHRISTMAS
    occasion_date DATE NOT NULL, -- 기념일 날짜(한국 날짜). 예: 2026-12-25
    title VARCHAR(100) NOT NULL, -- 알림 제목. 예: 젠남
    content TEXT NOT NULL, -- 알림 본문. 예: 메리 크리스마스!
    sent_at TIMESTAMPTZ(6), -- 실제로 FCM에 보낸 시각. 비어 있으면 아직 못 보낸 것(다시 보낼 대상)
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),

    CONSTRAINT fk_notification_deliveries_member_id
        FOREIGN KEY (member_id) REFERENCES public.members (id),
    CONSTRAINT fk_notification_deliveries_persona_id
        FOREIGN KEY (persona_id) REFERENCES public.personas (id)
);

CREATE INDEX idx_notification_deliveries_member_id ON public.notification_deliveries (member_id);
-- 보내기 전에 "이 사유·페르소나·날짜로 이미 기록이 있나"를 조회할 때 쓴다. 중복 방지는 서비스 코드가 맡는다.
CREATE INDEX idx_notification_deliveries_occasion
    ON public.notification_deliveries (occasion_key, persona_id, occasion_date);
