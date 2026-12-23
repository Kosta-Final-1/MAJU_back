-- members 테이블이 먼저 있어야 한다.
-- 구독 상품. 가격을 바꾸면 기존 구독자의 다음 결제 금액도 바뀐다.
CREATE TABLE public.subscription_products (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    price BIGINT NOT NULL,
    period_months INT NOT NULL,
    persona_limit INT NOT NULL,
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 가격은 임시값
INSERT INTO public.subscription_products (name, price, period_months, persona_limit)
VALUES ('월간구독', 9900, 1, 5),
       ('연간구독', 99000, 12, 5);

-- 회원마다 한 줄. 결제에서 구독을 찾을 때 회원으로 찾으므로 member_id는 반드시 유일해야 한다.
CREATE TABLE public.subscriptions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES public.members (id),
    subscription_product_id BIGINT NOT NULL REFERENCES public.subscription_products (id),
    status VARCHAR(30) NOT NULL,
    customer_key VARCHAR(50) NOT NULL,
    billing_key_encrypted VARCHAR(512),
    started_at TIMESTAMPTZ(6),
    current_period_end TIMESTAMPTZ(6),
    next_billing_at TIMESTAMPTZ(6),
    renewal_failure_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_subscriptions_member_id UNIQUE (member_id),
    CONSTRAINT uq_subscriptions_customer_key UNIQUE (customer_key),
    CONSTRAINT ck_subscriptions_status CHECK (
        status IN ('PENDING', 'PROCESSING', 'ACTIVE', 'PAST_DUE', 'CANCEL_SCHEDULED', 'EXPIRED', 'FAILED'))
);
CREATE INDEX idx_subscriptions_next_billing ON public.subscriptions (next_billing_at);

-- 결제 한 건. 상품과 금액은 결제 당시의 값이다. 구독과는 직접 연결하지 않는다. 상태는 member_payments에만 둔다.
CREATE TABLE public.payments (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    subscription_product_id BIGINT NOT NULL REFERENCES public.subscription_products (id),
    order_id VARCHAR(64) NOT NULL,
    payment_key VARCHAR(200),
    amount BIGINT NOT NULL,
    approved_at TIMESTAMPTZ(6),
    canceled_at TIMESTAMPTZ(6),
    cancel_reason VARCHAR(200),
    failure_code VARCHAR(100),
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_payments_order_id UNIQUE (order_id)
);

-- 누구의 결제인지. 결제 한 건에 한 줄이다.
CREATE TABLE public.member_payments (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    member_id BIGINT NOT NULL REFERENCES public.members (id),
    payment_id BIGINT NOT NULL REFERENCES public.payments (id),
    status VARCHAR(30) NOT NULL,
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_member_payments_payment_id UNIQUE (payment_id),
    CONSTRAINT ck_member_payments_status CHECK (
        status IN ('PAID', 'FAILED', 'CANCELED'))
);
CREATE INDEX idx_member_payments_member_id ON public.member_payments (member_id);
