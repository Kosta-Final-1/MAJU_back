# MAJU-179 회원가입 이메일 인증 API

| 도메인 | HTTP 메서드 | 기능명 | API Path | 요청/응답 | 비고 |
|---|---|---|---|---|---|
| 이메일 | POST | 인증번호 발송·재발송 | /api/auth/email-verifications | 200, 400, 409, 410, 429, 503 | 가입 가능 여부 확인 포함 |
| 이메일 | POST | 인증번호 확인 | /api/auth/email-verifications/confirm | 200, 400, 410, 503 | 가입용 일회성 토큰 발급 |
| 인증 | POST | 회원가입 | /api/auth/signup | 201, 400, 409, 410, 503 | verificationToken 필수 |

세 API는 로그인 없이 호출한다. 이메일은 앞뒤 공백 제거 및 소문자 변환 후 비교한다. 기존 email-availability 호출은 선택 사항이며 인증을 대신하지 않는다. 기존 프론트는 토큰 없이 가입할 수 없으므로 MAJU-180과 배포 시점을 맞춘다.

### Headers

| 항목 | 예시 값 | 필수 | 설명 |
|---|---|---|---|
| Content-Type | application/json | 예 | 세 요청 공통 |

### Query Parameters

| 항목 | 타입 | 필수 | 예시 값 | 설명 |
|---|---|---|---|---|
| 없음 | — | — | — | — |

## 1. 인증번호 발송

### 목적

가입할 수 있는 주소로 인증번호를 보낸다. 같은 주소로 60초 이내에 재발송할 수 없다. IP별로 최초 요청부터 1시간 동안 30회까지 요청할 수 있다. 중복 조회 전 집계하므로 재발송 대기 중 거절된 요청도 포함된다.

각 한도는 최초 발급부터 1시간 동안 적용한다. 같은 IP와 이메일 조합은 5회, 이메일 전체는 10회까지 발급한다. Redis에서 발급을 허용한 경우에만 집계한다. SMTP 전송이 실패하면 60초 대기는 해제하지만 이미 사용한 발급 횟수는 유지한다. IP는 서버가 확인한 원격 주소를 사용한다. 프록시 환경에서는 신뢰하는 프록시에서만 실제 클라이언트 주소가 전달되는지 확인한다.

### Request

```json
{"email":"member@example.com"}
```

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| email | String | 예 | 유효한 이메일, 최대 255자 |

### Response

**200 OK**

```json
{"verificationId":"550e8400-e29b-41d4-a716-446655440000","expiresInSeconds":298,"resendAfterSeconds":58}
```

| 필드 | 타입 | 설명 |
|---|---|---|
| verificationId | UUID | 발급 건 식별자. 확인 요청까지 메모리에 보관 |
| expiresInSeconds | Long | 발급 처리와 메일 전송 시간을 반영한 예상 유효시간(초), 최대 300 |
| resendAfterSeconds | Long | 예상 재발송 대기시간(초), 최대 60. 누적 한도는 별도 적용 |

두 시간은 화면 표시용 추정치다. 실제 허용 여부는 Redis 상태로 판단하고 429 응답 시 Retry-After를 우선 적용한다.

## 2. 인증번호 확인

### 목적

인증번호를 한 번만 사용해 가입 토큰을 받는다. 회원은 아직 생성되지 않는다. 발급 건마다 코드와 실패 횟수를 분리한다. 재발송은 다른 발급 건을 폐기하지 않는다. 이전 번호는 해당 발급 ID와 함께 유효기간 내에만 쓸 수 있다.

### Request

```json
{"email":"member@example.com","verificationId":"550e8400-e29b-41d4-a716-446655440000","verificationCode":"012345"}
```

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| email | String | 예 | 발송한 주소, 최대 255자 |
| verificationId | UUID | 예 | 발급 응답에서 받은 값. 재발송 성공 시 새 값 사용 |
| verificationCode | String | 예 | 숫자 6자리. 앞자리 0 유지 |

### Response

**200 OK**

```json
{"verificationToken":"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopq","expiresInSeconds":1800}
```

| 필드 | 타입 | 설명 |
|---|---|---|
| verificationToken | String | 가입에만 사용하는 43자 Base64URL 토큰. 메모리에만 보관 |
| expiresInSeconds | Long | 확인 성공 시점부터 30분(초 단위) |

## 3. 회원가입

### 목적

중복 확인 후 같은 이메일의 토큰을 소진하고 회원을 저장한다. 주소가 다르면 토큰을 유지한다. 토큰 소진 후 DB 저장이 실패하면 재인증해야 한다.

### Request

```json
{"email":"member@example.com","password":"test1234","nickname":"마주","verificationToken":"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopq"}
```

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| email | String | 예 | 인증한 주소, 최대 255자 |
| password | String | 예 | 영문 또는 숫자 4~30자 |
| nickname | String | 예 | 공백만으로 구성할 수 없는 2~15자 |
| verificationToken | String | 예 | 확인 응답의 43자 토큰 |

### Response

**201 Created**

```json
{"id":105}
```

| 필드 | 타입 | 설명 |
|---|---|---|
| id | Long | 생성된 회원 ID |

## 오류 응답

```json
{"code":"INVALID_REQUEST","message":"요청 내용을 확인해 주세요.","date":"2026-12-22T19:30:00+09:00"}
```

| Case | HTTP | code | 발생 조건과 대응 |
|---|---|---|---|
| 1 | 400 | INVALID_REQUEST | 요청 형식 또는 필수값 오류 |
| 2 | 409 | DUPLICATE_EMAIL | 발송 또는 가입 시 이미 사용 중인 주소 |
| 3 | 429 | VERIFICATION_RATE_LIMITED | 발송 제한. Retry-After 헤더의 초만큼 대기 |
| 4 | 400 | INVALID_VERIFICATION_CODE | 인증번호 오답. 재입력 |
| 5 | 410 | VERIFICATION_EXPIRED | 만료·소진·5회 오답 또는 발급 ID 불일치. 재발송 |
| 6 | 400 | INVALID_VERIFICATION_TOKEN | 다른 이메일의 토큰. 재인증 |
| 7 | 410 | VERIFICATION_TOKEN_EXPIRED | 없거나 만료·소진된 토큰. 가입 입력값 유지 후 재인증 |
| 8 | 503 | VERIFICATION_UNAVAILABLE | 인증 저장소 또는 메일 등 일시 장애 |

## Bruno 확인 순서

1. 로컬 변수 `signupEmail`에 수신 가능한 테스트 주소를, `signupPassword`에 테스트 비밀번호를 설정한다.
2. `request-email-code` 실행 시 verificationId가 자동 저장된다. 받은 6자리 번호를 `verificationCode`에 입력한다.
3. `confirm-email`을 실행하면 응답 토큰이 런타임 변수 `verificationToken`에 저장된다.
4. `signup` → `login` → `get-me` → `update-me` 순으로 확인한다. 로그인과 가입에서 같은 주소와 비밀번호를 사용한다.
5. `logout`과 `withdraw`는 별도로 확인한다. 로그아웃 후 탈퇴를 테스트하려면 다시 로그인한다. 탈퇴는 삭제해도 되는 테스트 계정으로만 실행한다.

실제 계정, 비밀번호, 코드, 토큰은 컬렉션에 저장하지 않는다.

### 생일 테스트

`member/birthday`에서 미가입 테스트 주소와 비밀번호를 `birthdayTestEmail`, `birthdayTestPassword`로 지정한다. `birthday-request-email-code`를 실행한 뒤 수신한 번호를 `birthdayVerificationCode`로 설정한다. `birthday-confirm-email` → `signup-test-member` → `login-test-member` 순으로 실행한다. 발급 ID와 가입 토큰은 생일 전용 런타임 변수로 전달된다. 로그인 성공 후에만 생일 조회 및 수정 요청을 실행한다.
