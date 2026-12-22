# 결제·구독 구현 계획

작성일 2026-12-20. 기준 코드는 이전 프로젝트 `urr-paymentService`와 `origin/dev`(885127b)다.

## 0. 요약

- 이전 코드는 결제창에서 한 번 결제하는 **단건 결제**다. 월간·연간 구독과 다음 결제일이 필요하므로 토스 **자동결제(빌링키)** 로 바꾼다. 결제 상태, 토스 호출, 취소 흐름은 고쳐서 재사용한다.
- 토스는 정기결제 스케줄링을 제공하지 않는다. 결제일마다 우리 서버의 배치가 결제 API를 호출한다.
- 이메일은 결제 트랜잭션 안에서 보내지 않는다. 커밋이 끝난 뒤 별도 스레드에서 보낸다.
- 테이블은 `subscription_products`, `subscriptions`, `payments`, `member_payments` 네 개다. 상품은 enum이 아니라 테이블이고, 결제 상태는 `payments`가 아니라 `member_payments`에만 둔다. (팀원 의견을 받아들여 1장 계획에서 바뀜. 3-3 참고)
- 브랜치는 필수 4개와 선택 1개(SQS)다. 토스 가입은 승인 대기가 있어 **코드보다 먼저 시작한다.**

## 1. 먼저 정할 것

코드를 쓰기 전에 답이 필요한 항목이다. "계획의 기준"으로 진행하고, 다르게 정해지면 그 값만 바꾼다.

| # | 정할 것 | 계획의 기준 | 이유 |
|---|---|---|---|
| 1 | 유료 회원의 페르소나 한도 | **5개로 확정** (무료 3 + 추가 2) | `requirements.md`, `erd.md`, 11/24 회의록과 같다 |
| 2 | 월간·연간 가격 | 미정. 개발용 임시값 9,900원 / 99,000원 | 팀 문서에 가격이 없다 |
| 3 | 환불 조건 | 최근 결제 후 **7일 이내 전액 환불**, 그 뒤에는 해지만 가능 | 팀 문서에 기준이 없다. 일단 전액 환불만 만든다. 부분 환불은 7장 |
| 4 | 해지 시점 | 즉시 끊지 않고 이용 종료일까지 유지 | 팀 결정 #5 |
| 5 | 만료 후 한도를 넘는 페르소나 | 최근 수정한 3개만 남기고 `INACTIVE`. 재구독하면 다시 `ACTIVE` | 팀 결정 #3. 남길 3개를 고르는 기준은 새로 정한 것이라 확인이 필요하다 |
| 6 | 결제 예정 이메일 시점 | 결제 **3일 전** 오전 10시 | "얼마 남지 않았을 때"의 기준이 없다 |
| 7 | 갱신 결제 실패 | 하루 간격으로 최대 3번 시도한 뒤 만료. 그동안 혜택 유지 | 카드 한도 같은 일시적 실패로 바로 끊지 않기 위해서다 |
| 8 | SQS | 필수에서 제외하고 마지막 선택 브랜치로 둔다 | 노션 할 일에는 "결제및구독+SQS"로 적혀 있다. 서버가 하나라 DB 저장 방식만으로 요구사항을 채울 수 있다 |

## 2. 직접 해야 하는 외부 작업

### 2-1. 오늘 바로 시작 (기다리는 시간이 있음)

**토스페이먼츠**

- [ ] [개발자센터](https://developers.tosspayments.com) 가입. 전자결제 계약 전에도 테스트 키가 나온다.
- [ ] API 키 메뉴에서 **"API 개별 연동 키"** 의 `test_ck_…`(프론트), `test_sk_…`(백엔드)를 복사한다. `test_gck`/`test_gsk`로 시작하는 키는 쓰지 않는다.
- [ ] **테스트 키로 카드 등록창이 열리는지 확인한다.** 공식 문서에는 자동결제가 "추가 계약 후 사용"이라고 되어 있고, 테스트 키로도 계약 없이 되는지는 명확히 나와 있지 않다. `NOT_SUPPORTED_METHOD`가 나오면 고객센터(1544-7772)에 테스트 상점의 자동결제 사용을 문의한다.
- [ ] 이전 프로젝트의 키는 쓰지 않는다. `application.yaml`과 README에 키가 그대로 커밋되어 있다.

> 자동결제가 막히면 이전 코드처럼 결제창 단건 결제로 바꾼다. 이때 "다음 결제일"은 "이용 만료일"이 되고, 자동 갱신 대신 사용자가 다시 결제한다. 영향을 받는 브랜치는 1, 2, 4번이다.

**이메일 발송**

- [ ] 발송 계정을 정한다 (예: Gmail 앱 비밀번호, 또는 회사 SMTP 계정). 외부 서비스 가입·승인 대기가 없어 바로 쓸 수 있다.
- [ ] `build.gradle`에 `spring-boot-starter-mail` 추가.
- [ ] 로컬/CI에서 비용 없이 테스트하도록, 메일 발송을 끌 수 있는 설정값을 둔다.

### 2-2. 배포 전까지

- [ ] EC2의 `~/maju/backend.env`에 값을 추가한다. 배포 이미지에는 `application.properties`가 들어가지 않으므로 아래 이름을 그대로 쓴다.

  ```properties
  APP_TOSS_SECRET_KEY=
  APP_BILLING_ENCRYPTION_KEY=
  APP_MAIL_ENABLED=true
  SPRING_MAIL_HOST=
  SPRING_MAIL_PORT=587
  SPRING_MAIL_USERNAME=
  SPRING_MAIL_PASSWORD=
  SPRING_TASK_SCHEDULING_POOL_SIZE=3
  ```

- [ ] `APP_BILLING_ENCRYPTION_KEY`는 로컬과 운영에서 서로 다른 값을 만든다. **운영 값을 잃어버리면 저장된 빌링키를 풀 수 없어** 모든 회원이 카드를 다시 등록해야 한다.

  ```powershell
  $b = New-Object byte[] 32; [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b); [Convert]::ToBase64String($b)
  ```

- [ ] `main`에 머지하기 **전에** 운영 DB에 새 SQL을 실행한다. 이 저장소에는 SQL을 자동으로 적용하는 도구가 없다.
- [ ] 프론트 배포 환경변수에 `test_ck_…`를 넣는다. 시크릿 키는 프론트에 넣지 않는다.

### 2-3. 팀과 맞출 것

- [ ] 1장의 2~8번 항목 결정
- [ ] Jira 이슈 4개 생성 (4장의 필수 브랜치마다 하나. SQS까지 하면 5개). 커밋 훅이 브랜치 이름에서 `MAJU-숫자`를 찾아 메시지에 붙인다.
- [ ] 페르소나 담당자에게 3번 브랜치가 `PersonaServiceImpl`, `PersonaRepository`, `Persona`, `PersonaErrorCode`, `PersonaExceptionHandler`를 수정한다고 알린다.
- [ ] 프론트 담당자에게 5장의 API와 카드 등록 흐름을 공유한다.
- [ ] ERDCloud를 3-3의 변경점에 맞게 고친다.

## 3. 설계

### 3-1. 이전 코드에서 가져올 것과 바꿀 것

| 이전 코드 | MAJU | 바꾸는 이유 |
|---|---|---|
| `PaymentStatus` (PENDING/PAID/FAILED/CANCELED) | `PAID`/`FAILED`/`CANCELED` 세 가지만 남기고 `Payment`가 아닌 `MemberPayment`에 둠 | 결과를 모를 때는 저장하지 않고 즉시 조회로 확정하므로 `PENDING`이 필요 없고, 환불도 같은 이유로 `CANCEL_REQUESTED`가 필요 없다 |
| `Payment`의 상태 변경 메서드 | `Payment`는 승인 결과를 안 뒤에만 `createPaid`/`createFailed`로 만든다. 취소 정보를 남기는 메서드는 3번 브랜치(환불)에서 추가. `LocalDateTime` → `Instant` | 상태 저장이 `MemberPayment`로 옮겨가 `Payment`는 대부분 불변이다 |
| `TossPaymentClient`의 Basic 인증, `cancelPayment` | 유지. 빌링키 발급·자동결제·조회·빌링키 삭제 추가 | 자동결제로 전환 |
| 이미 처리된 결제를 다시 요청하면 기존 결과 반환 | 유지 | 중복 결제 방지 |
| `ErrorCode`, `ApiResponse`, `GlobalExceptionHandler` | `SubscriptionErrorCode` + `ApiError` + 컨트롤러별 예외 처리기 | 이 저장소의 오류 응답 형식 |
| `X-User-Id` 헤더 | `@AuthenticationPrincipal Jwt`의 subject | 헤더는 누구나 바꿔 보낼 수 있다 |
| `PaymentItem`, `PaymentType`, 티켓·이벤트·커뮤니티 클라이언트 | 가져오지 않음 | 구독 상품 하나만 결제하고 서버도 하나다 |
| `PaymentSqsPublisher` | 선택 브랜치에서만 사용 | 1장 8번 |

**그대로 옮기면 안 되는 부분 5가지**

1. **승인 결과를 모를 때 실패로 처리한다.** `tossSuccess()`는 타임아웃도 `FAILED`로 바꾼다. 토스에서는 돈이 빠졌는데 우리 DB는 실패로 남을 수 있다. 거절(4xx)과 결과 모름(타임아웃·5xx·409)을 나누고(`TossDeclinedException`/`TossResultUnknownException`), 모르는 경우 그 자리에서 바로 `findByOrderId`로 조회해 확정한다. `PENDING`으로 저장해 두고 나중에 배치로 확정하지 않는다 — 이 조회마저 실패하면 기록이 남지 않는 위험은 감수하고, 필요하면 주문번호를 로그로 남겨 수동으로 확인한다.
2. **트랜잭션 안에서 토스를 호출한다.** 응답을 기다리는 동안 DB 연결을 잡고, 커밋이 실패하면 결제와 DB가 어긋난다. `토스 호출 → 결과를 안 뒤에 저장`으로 나눈다.
3. **금액을 클라이언트에서 받는다.** 첫 요청부터 1원으로 보내면 1원짜리 주문이 만들어진다. 금액은 서버의 상품 정보(`SubscriptionProduct`)에서 정한다.
4. **응답 제한이 5초다.** 토스는 자동결제 API에 60초 이상을 권장한다. 5초면 1번 상황이 자주 생긴다.
5. **중복 방지 키가 없다.** 결제와 취소 요청에 `Idempotency-Key`를 넣는다. 같은 키로 다시 보내면 토스가 새로 처리하지 않고 첫 응답을 돌려준다(15일 유효).

### 3-2. 패키지

```text
web.mvc.maju_back
  subscription/
    controller/   SubscriptionController, SubscriptionProductController, PaymentController, SubscriptionExceptionHandler
    service/      SubscriptionCheckoutService   카드 등록 + 첫 결제 (트랜잭션 없음, 순서만 조립)
                  SubscriptionStateService      상태 저장 (짧은 트랜잭션)
                  SubscriptionQueryService      내 구독, 결제 내역
                  SubscriptionCancelService     해지, 환불
                  SubscriptionRenewalService    갱신, 만료, 결과 확인
                  SubscriptionScheduler
                  PersonaLimitService           회원의 현재 한도
    domain/       SubscriptionProduct, Subscription, SubscriptionStatus, Payment, MemberPayment,
                  PaymentStatus(PAID/FAILED/CANCELED, MemberPayment에만 둠)
    repository/   SubscriptionRepository, PaymentRepository, SubscriptionProductRepository,
                  MemberPaymentRepository
    dto/   exception/
    toss/         TossPaymentClient, TossClientConfig, 요청·응답 record, 예외 2개
  mail/
    service/      MailNotificationListener   커밋 뒤에 문구를 만들어 발송
```

### 3-3. 테이블

파일은 `docs/sql/create/create_subscription.sql` 하나다.

상품 테이블을 따로 두고, 구독과 결제는 직접 연결하지 않는다(둘 다 `subscription_product_id`만 각자 가짐). 결제가 누구의 것인지와 그 결과는 `member_payments`에 담아 `payments`와 분리한다. 1장 계획에서 "상품은 enum, `payments.subscription_id`로 연결"로 적었던 것을 팀원 의견을 받아 이렇게 바꿨다.

```sql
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
        status IN ('PENDING', 'ACTIVE', 'PAST_DUE', 'CANCEL_SCHEDULED', 'EXPIRED', 'FAILED'))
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
```

구독 중인 상품은 `subscriptions.subscription_product_id`로 보고, 결제 당시의 상품·금액은 `payments.subscription_product_id`로 본다. 구독 상품이 바뀌어도 지난 결제 기록은 그대로 남는다.

**팀 ERD와 다른 점**

- 금액은 `DECIMAL(12,2)` 대신 `BIGINT`다. 원화에는 소수점이 없다.
- 환불 테이블이 없다. 환불은 전액만 하므로 `payments`의 `canceled_at`, `cancel_reason`으로 기록한다.
- 구독은 회원당 한 줄이다. 카드 번호 표시(`card_number_masked`)는 2번 브랜치에서 컬럼을 추가해 넣는다.
- `payments`에는 결제제공사 컬럼과 `subscription_id`가 없다. 토스 하나만 쓰고, 결제와 구독은 직접 연결하지 않는다(위 참고).
- `payments`에는 `status`가 없다. 결제가 누구의 것인지와 상태는 `member_payments`에만 둔다.

**이 구성으로 포기한 것**

- 지난 구독 이력: 다시 구독하면 같은 줄을 덮어쓴다. 결제 내역은 `payments`/`member_payments`에 모두 남는다.
- 가격 유지: 가격은 `subscription_products`에 있어 바꾸면 기존 구독자도 다음 결제부터 새 가격이 적용된다.
- 결과를 모르는 결제의 기록: `findByOrderId` 조회마저 실패하면 아무 것도 남지 않는다(3-1 참고). 받아들인 위험이다.

### 3-4. 구독 상태

```text
PENDING ──첫 결제 성공──▶ ACTIVE ──해지 신청──▶ CANCEL_SCHEDULED ──이용 종료일──▶ EXPIRED
   │                      │  ▲                        │
   └─첫 결제 거절─▶ FAILED  │  └─재시도 성공─┐         └──환불──▶ EXPIRED
                          ├─갱신 거절──▶ PAST_DUE ──3번째 실패──▶ EXPIRED
                          └─환불──▶ EXPIRED
```

`FAILED`, `EXPIRED`에서 다시 구독하면 같은 줄이 `PENDING`으로 돌아간다.

유료 혜택이 있는 상태는 `ACTIVE`, `PAST_DUE`, `CANCEL_SCHEDULED`다. 날짜를 매번 비교하지 않고 상태로만 판단하고, 상태는 배치가 바꾼다.

### 3-5. 흐름

**구독 시작**

```text
[프론트] 상품 선택
  → POST /api/subscriptions/checkout       서버가 customerKey(UUID)와 금액을 준다
  → payment.requestBillingAuth({ method: "CARD", successUrl, failUrl })
  → successUrl?customerKey=…&authKey=…     authKey는 한 번만 쓸 수 있다
  → POST /api/subscriptions { productId, authKey, customerKey }

[서버] /checkout: 회원의 구독 줄이 없으면 PENDING으로 만들고 customerKey를 발급한다.
                 FAILED·EXPIRED면 같은 줄을 PENDING으로 되돌린다. 이용 중이면 409.
       /subscriptions:
       1. customerKey와 productId가 그 구독의 것인지 확인
       2. 토스: 빌링키 발급                                    (트랜잭션 밖)
       3. 구독 행 잠금 → 빌링키 암호화 저장                     (트랜잭션 1, 이 시점엔 Payment가 아직 없음)
       4. 토스: 자동결제 승인. 중복 방지 키 = orderId          (트랜잭션 밖)
       5-a. 성공: Payment.createPaid + MemberPayment(PAID) 저장,
                  구독 ACTIVE, 다음 결제일 계산,
                  INACTIVE 페르소나 복구                       (트랜잭션 2) → 201, 커밋 뒤 이메일
       5-b. 거절: Payment.createFailed + MemberPayment(FAILED) 저장,
                  구독 FAILED                                  (트랜잭션 2) → 402 PAYMENT_DECLINED
       5-c. 모름: 그 자리에서 findByOrderId로 다시 조회 → 있으면 5-a, 없거나 실패 상태면 5-b.
                  이 조회마저 실패하면 아무 것도 저장하지 않고 주문번호를 로그로 남긴다 → 202
```

Payment는 승인 결과를 안 뒤에만 `createPaid`/`createFailed`로 만들고, 그전에는 어떤 행도 만들지 않는다(3-1 참고). 그래서 "결제를 PENDING으로 만들어 두고 나중에 확정"하는 단계가 없다.

**결과 확인**: `PENDING` 결제를 두고 배치로 나중에 확정하지 않는다. 결과를 모르면 5-c처럼 같은 요청 안에서 즉시 재조회해 그 자리에서 확정한다. 그래서 "몇 분마다 PENDING 결제를 조회하는" 별도 배치는 없다. 갱신 결제도 같은 방식(5-a/5-b/5-c)으로 확정한다.

**환불**: 토스 취소 호출(트랜잭션 밖) → 성공하면 Payment에 취소 정보(`canceled_at`, `cancel_reason`) 기록 + MemberPayment 상태를 `CANCELED`로 바꾸고 구독을 만료한다. 거절되면 그대로 `PAID`로 둔다. 결과를 모르면 구독 시작과 같은 방식으로 그 자리에서 재조회해 확정한다. `CANCEL_REQUESTED` 같은 중간 상태를 저장해 두지 않으므로, 이 재조회마저 실패하면 환불됐는데 구독이 남을 위험을 감수한다(3-1 참고). Payment를 바꾸는 메서드는 아직 없고 3번 브랜치에서 추가한다.

**갱신** (매일 09~20시 매시 정각, `Asia/Seoul`): 하루 한 번만 돌리면 그 순간 배포 중일 때 그날 결제를 놓친다. 매시 돌려도 이미 처리한 구독은 다음 결제일이 바뀌어 다시 잡히지 않는다.

1. `next_billing_at <= 지금`인 `ACTIVE`, `PAST_DUE` 구독을 찾는다.
2. 탈퇴한 회원이면 결제하지 않고 만료한다. 회원 탈퇴 코드를 고치지 않아도 탈퇴 후 결제를 막을 수 있다.
3. 주문번호는 `sub-{구독ID}-{결제기준일}-{시도번호}`다. 배치가 겹쳐도 유일성 제약에 막혀 두 번 결제되지 않는다.
4. 성공하면 기간을 늘린다. 거절되면 `PAST_DUE`로 바꾸고 다음 시도를 하루 뒤로 미룬다. 세 번째 실패면 만료한다.
5. `CANCEL_SCHEDULED`이고 이용 종료일이 지난 구독은 만료한다.

**만료 공통 처리**: 구독 `EXPIRED` → 한도를 넘는 페르소나 `INACTIVE` → 커밋 후 토스 빌링키 삭제. 채팅방 생성과 메시지 전송은 이미 `ACTIVE`가 아닌 페르소나를 막고 있어 채팅 코드는 고치지 않는다.

**다음 결제일 계산**: 직전 결제일에 한 달씩 더하면 1/31 → 2/28 → 3/28로 날짜가 밀린다. 항상 **첫 시작일**에서 `plusMonths(주기 × 회차)`로 계산해 1/31 → 2/28 → 3/31이 되게 한다. 시각은 한국 시간 00시로 맞춘다.

### 3-6. 이메일

| 종류 | 보내는 시점 | 제목 예시 |
|---|---|---|
| 결제 완료 | 첫 결제·갱신 성공 | `[MAJU] 월간구독 결제 완료. 다음 결제일 2027-01-21` |
| 결제 예정 | 3일 전 10시 배치 | `[MAJU] 2027-01-21에 월간구독 9,900원이 결제될 예정입니다.` |
| 해지 | 해지 신청 | `[MAJU] 구독이 해지되었습니다. 2027-01-21까지 이용할 수 있습니다.` |
| 해지 (환불) | 환불 완료 | `[MAJU] 9,900원 환불이 완료되어 구독이 종료되었습니다.` |
| 해지 (결제 실패) | 세 번째 갱신 실패 | `[MAJU] 결제에 실패하여 구독이 종료되었습니다.` |

- 이메일 테이블은 두지 않는다. 상태를 바꾸는 트랜잭션에서 이벤트를 발행하고, `@TransactionalEventListener`(커밋 뒤) + `@Async`로 보낸다. 롤백되면 메일이 나가지 않고, 메일 때문에 결제 응답이 늦어지지 않는다.
- 결제 예정 메일은 `reminded_billing_at`으로 같은 회차에 한 번만 보낸다. **발송에 성공한 뒤에** 기록해, 실패하면 다음 날 배치가 다시 보낸다. 이 컬럼은 아직 `subscriptions` 테이블에 없어서, 4번 브랜치에서 `ALTER TABLE`로 추가한다.
- **결제 완료·해지 메일은 발송에 실패하거나 그 순간 서버가 꺼지면 다시 보내지 않는다.** 로그만 남긴다. 결제와 구독 내역은 화면에서 확인할 수 있다.
- 해지한 구독에는 결제 예정 메일을 보내지 않는다.
- `app.mail.enabled=false`가 기본값이며, 이때 메일 대신 로그를 남긴다. 로컬과 CI에서 비용이 들지 않는다.
- 로그에는 빌링키를 남기지 않는다.

## 4. 브랜치와 작업

모든 브랜치는 최신 `dev`에서 만들고 PR도 `dev`로 보낸다. `{n}`에는 Jira 이슈 번호를 넣는다.

| 순서 | 브랜치 | 내용 | 먼저 필요한 것 |
|---|---|---|---|
| 1 | `feat/MAJU-69-subscription-base` | 테이블, 엔티티, 상품 조회, 토스 연동 | 1장 결정, 토스 테스트 키 |
| 2 | `feat/MAJU-{n}-subscription-checkout` | 카드 등록, 첫 결제, 결과 확인, 내 구독·결제 내역 조회 | 1 |
| 3 | `feat/MAJU-{n}-subscription-cancel` | 해지, 환불, 페르소나 한도 | 2 |
| 4 | `feat/MAJU-{n}-subscription-renewal-mail` | 자동 갱신, 만료, 이메일 발송 | 3 |
| 5 (선택) | `feat/MAJU-{n}-mail-sqs` | 발송을 SQS로 전달 | 4 |

각 브랜치 안의 소제목은 커밋을 나누는 단위다. PR이 커진 만큼 리뷰어가 커밋 순서대로 볼 수 있게 한다.

프론트 저장소는 `feat/MAJU-{n}-subscription-page` 하나로 상품 선택, 카드 등록, 구독 관리, 결제 내역 화면을 만든다.

### 1. subscription-base (완료)

**테이블과 상품 조회**

- [x] `create_subscription.sql` (`subscription_products`, `subscriptions`, `payments`, `member_payments`), 엔티티와 리포지토리
- [x] `SubscriptionProduct` 테이블 + 시드 데이터 (월간·연간). enum이 아니라 테이블로 바뀜 (3-3 참고)
- [x] `GET /api/subscription-products` (`SubscriptionProductResponse` 목록을 배열 그대로 반환, `{code,message,data}`로 감싸지 않음)
- [ ] 다음 결제일 계산, 상태 변경 메서드는 2번 브랜치(결제 흐름을 쓸 때)로 미룸
- [ ] 로컬 DB에는 앱을 켜기 전에 SQL을 먼저 실행한다. 로컬 설정이 `ddl-auto=update`라서 앱을 먼저 켜면 제약 조건 일부가 빠진 테이블이 생긴다.

**토스 연동**

- [x] `tossRestClient` 빈: 기존 `embeddingRestClient`처럼 `@Qualifier`로 구분
- [x] `issueBillingKey`, `charge`, `findByOrderId`
- [ ] `cancel`(환불), `deleteBillingKey`(만료 시 삭제)은 각각 3번, 4번 브랜치에서 추가
- [x] 예외 구분: `TossDeclinedException`(4xx, 409 제외), `TossResultUnknownException`(타임아웃, 5xx, 409)
- [x] 빌링키 AES-256-GCM 암호화 (`BillingKeyEncryptor`)
- [x] 키가 없어도 앱은 켜지게 기본값을 빈 문자열로 둔다. CI에는 토스 키가 없다.

**완료 확인**

- [x] `BillingKeyEncryptorTest`: 암호화 후 복호화, 매번 다른 IV, 키 없을 때 실행 시점 실패
- [x] `SubscriptionProductControllerTest`, `SubscriptionProductServiceTest`: 상품 목록 조회
- [x] `TossPaymentClientTest`: 가짜 서버 응답으로 성공·거절·타임아웃 구분
- [ ] 실제 테스트 키로 카드 등록부터 빌링키 발급까지 한 번 (수동 확인)

### 2. subscription-checkout

**구독 시작**

- [ ] `ALTER TABLE subscriptions ADD COLUMN card_number_masked VARCHAR(30)` (3-3 참고)
- [ ] `POST /api/subscriptions/checkout`, `POST /api/subscriptions`
- [ ] 외부 호출은 `SubscriptionPrepareService`, 저장은 `SubscriptionStateService`로 나눈다. 같은 클래스 안에서 `@Transactional` 메서드를 부르면 트랜잭션이 적용되지 않는다.
- [ ] 결과를 모르면 그 자리에서 `findByOrderId`로 재조회해 확정한다(3-5 참고, `PENDING` 결제를 저장해 두고 배치로 나중에 확정하지 않음)
- [ ] `Subscription`에 다음 결제일 계산, 상태 변경 메서드 추가 (1번 브랜치에서 미룬 부분)

**조회**

- [ ] `GET /api/subscriptions/me`: 무료 회원도 `200`과 `FREE`로 응답
- [ ] `GET /api/payments`: 최근 순, 페이지 단위

**완료 확인**

- 성공·거절·타임아웃 후 확정, 중복 클릭 시 결제 1건, 다른 회원의 `customerKey` 거부, 완료 처리를 두 번 불러도 결과가 같음
- 무료·유료 응답, 다른 회원의 내역이 보이지 않음, 시각이 `+09:00`

### 3. subscription-cancel

**페르소나 한도**

- [ ] `PersonaLimitService.getLimit(memberId)`: 유료 상태면 구독 상품의 `personaLimit`(5), 아니면 3
- [ ] `activateDraft`에서 `ACTIVE` 개수가 한도 이상이면 `409 PERSONA_LIMIT_EXCEEDED`. 이 메서드는 이미 회원 행을 잠그므로 동시에 눌러도 한도를 넘지 않는다.
- [ ] `createPersona`에서도 같은 검사를 한다. 다 작성한 뒤에야 막히는 상황을 피하기 위해서다.
- [ ] `Persona.deactivate()`, 만료 공통 처리(초과분 비활성화), 구독 시 한도까지 복구
- [ ] 이미 3개를 넘게 만든 무료 회원이 있는지 DB에서 확인한다. 기존 페르소나는 그대로 두고 추가 생성만 막는다.

**해지와 환불**

- [ ] `POST /api/subscriptions/me/cancel`: 이용 종료일까지 유지하고 다음 결제일을 비운다
- [ ] `POST /api/payments/{paymentId}/refund`: 최근 결제이고 7일 이내일 때만 전액 환불. 성공하면 바로 만료 처리
- [ ] 환불 중복 방지 키는 `refund-{결제ID}`

**완료 확인**

- 무료 3개째 성공·4개째 거부, 유료 5개째 성공·6개째 거부, 동시 활성화, 만료 후 3개 유지, 재구독 후 복구
- 환불 7일 경계, 이미 환불한 결제, 다른 회원의 결제(404), 토스 타임아웃 후 확정, 해지 후 환불

### 4. subscription-renewal-mail

**자동 갱신**

- [ ] 갱신·재시도·만료 배치. `Clock`을 주입해 날짜를 바꿔 테스트
- [ ] 구독 하나가 실패해도 나머지는 계속 처리
- [ ] 스케줄러 스레드를 3개로 늘린다. 기본값은 1개라 토스 응답을 기다리는 동안 채팅 임베딩과 초안 정리 작업이 멈춘다.

**이메일**

- [ ] `build.gradle`에 `spring-boot-starter-mail` 추가
- [ ] `ALTER TABLE subscriptions ADD COLUMN reminded_billing_at TIMESTAMPTZ(6)` (3-6 참고)
- [ ] 첫 결제·갱신·해지·환불·만료에서 이벤트를 발행하고, 커밋 뒤 발송 리스너와 결제 예정 배치를 만든다
- [ ] `MailNotificationListener`, 비활성화 시 로그만 남기는 경로

**완료 확인**

- 성공 시 날짜 연장, 1·2·3번째 실패, 배치 중복 실행, 해지 예약 만료, 탈퇴 회원. 로컬에서는 `next_billing_at`을 과거로 바꿔 시연
- 종류별 1건만 발송, 상태 변경이 롤백되면 발송하지 않음, 발송 실패가 결제에 영향 없음, 같은 회차 예정 메일 1건. 본인 메일로 실제 수신

### 5. mail-sqs (선택)

- [ ] 커밋 뒤 리스너가 메일 서버를 직접 부르는 대신 SQS로 메일 내용을 보내고, 소비자가 받아서 발송한다. 실패한 메일을 다시 시도할 수 있게 된다. 이전 코드의 `SqsConfig`, `PaymentSqsPublisher`를 활용한다.
- [ ] **직접 할 일**: 서울 리전에 큐와 실패 보관 큐(DLQ) 생성, EC2 IAM 역할에 해당 큐의 전송·수신·삭제 권한 추가
- SQS는 같은 메시지를 두 번 줄 수 있어 같은 메일이 두 번 갈 수 있다.

## 5. API

모두 로그인이 필요하다. 상세 명세는 각 브랜치에서 `api-spec-format.md` 양식으로 작성한다.

| 메서드 | 경로 | 기능 | 응답 |
|---|---|---|---|
| `GET` | `/api/subscription-products` | 구독 상품 목록 (완료. 배열을 그대로 반환) | `200` |
| `POST` | `/api/subscriptions/checkout` | 카드 등록 준비 `{ productId }` | `200`, `400`, `404`, `409` |
| `POST` | `/api/subscriptions` | 구독 시작 `{ productId, authKey, customerKey }` | `201`, `202`, `400`, `402`, `409` |
| `GET` | `/api/subscriptions/me` | 내 구독, 다음 결제일, 페르소나 한도 | `200` |
| `GET` | `/api/payments?page=0&size=20` | 결제 내역 | `200` |
| `POST` | `/api/subscriptions/me/cancel` | 구독 해지 | `200`, `404`, `409` |
| `POST` | `/api/payments/{paymentId}/refund` | 환불 `{ reason }` | `200`, `202`, `404`, `409` |

`GET /api/subscriptions/me` 예시:

```json
{
  "status": "ACTIVE",
  "productId": 1,
  "productName": "월간구독",
  "price": 9900,
  "startedAt": "2026-12-21T14:00:00+09:00",
  "currentPeriodEnd": "2027-01-21T00:00:00+09:00",
  "nextBillingAt": "2027-01-21T00:00:00+09:00",
  "cardNumberMasked": "43301234****123*",
  "personaLimit": 5
}
```

`cardNumberMasked`는 지금 `subscriptions` 테이블에 컬럼이 없다. 2번 브랜치에서 컬럼을 추가하면서 함께 넣는다.

오류 코드: `PRODUCT_NOT_FOUND`, `SUBSCRIPTION_NOT_FOUND`, `PAYMENT_NOT_FOUND`(404), `SUBSCRIPTION_ALREADY_EXISTS`, `SUBSCRIPTION_NOT_CANCELABLE`, `REFUND_NOT_ALLOWED`, `PERSONA_LIMIT_EXCEEDED`(409), `PAYMENT_DECLINED`(402), `PAYMENT_PROVIDER_ERROR`(502)

## 6. 일정

최종 발표는 12/29이고 26~28일은 자료 정리 기간이라 **25일까지 개발을 끝내는 일정**이다.

| 날짜 | 개발 | 외부 작업 |
|---|---|---|
| 12/20 (일) | 1번 시작 (테이블, 상품 조회) | 토스 가입, 1장 결정, Jira 이슈 |
| 12/21 (월) | 1번 완료 (토스 연동) | 테스트 키로 카드 등록 확인 |
| 12/22 (화) | 2번 | 프론트에 API 공유 |
| 12/23 (수) | 3번 | - |
| 12/24 (목) | 4번 | 운영 환경변수, 운영 DB에 SQL 실행, 메일 발송 계정 준비 |
| 12/25 (금) | 배포 후 전체 확인, 오류 수정 | 실제 메일 수신 확인 |

**늦어질 때 줄이는 순서**: 5번(SQS) → 갱신 재시도(한 번 실패하면 바로 만료) → 결제 내역의 페이지 나누기. 2번의 결과 확인 작업과 중복 방지 키는 빼지 않는다.

### 발표 전 확인 시나리오

1. 무료 회원이 4번째 페르소나를 만들면 구독 안내가 나온다
2. 월간 구독 → 결제 완료 메일 → 다음 결제일 표시 → 4번째 페르소나 생성
3. 다음 결제일을 3일 뒤로 바꾸면 결제 예정 메일이 온다
4. 다음 결제일을 과거로 바꾸면 자동 결제되고 내역이 2건이 된다
5. 해지 → 메일 → 이용 종료일까지 유료 유지
6. 환불 → 무료 전환 → 한도를 넘는 페르소나 비활성화

## 7. 이번에 만들지 않는 것

- 월간 ↔ 연간 변경, 해지 취소, 부분 환불, 카드만 변경하기, 실패한 메일 다시 보내기. `requirements.md`에 "결제 수단 관리"가 있으므로 이번 범위에서 빼도 되는지 팀 확인이 필요하다.
- 부분 환불을 나중에 넣는 방법: `payments`에 `canceled_amount` 컬럼을 추가하고 토스 취소 요청에 `cancelAmount`를 보낸다. 결제 한 건에 여러 번 나눠 환불하려면 그때 환불 테이블이 필요하다. 먼저 "며칠 쓰면 얼마를 돌려줄지" 계산 규칙을 정해야 한다.
- 토스 웹훅. 자동결제는 승인 결과를 바로 응답하고 결제 완료 웹훅을 보내지 않는다.

## 참고

- 토스: [자동결제 연동](https://docs.tosspayments.com/guides/v2/billing/integration), [SDK requestBillingAuth](https://docs.tosspayments.com/sdk/v2/js/payment), [API 레퍼런스](https://docs.tosspayments.com/reference), [멱등키](https://docs.tosspayments.com/reference/using-api/authorization), [웹훅](https://docs.tosspayments.com/reference/using-api/webhook-events)
- 스프링 메일: [Spring Boot `spring-boot-starter-mail` 가이드](https://docs.spring.io/spring-boot/reference/io/email.html)
