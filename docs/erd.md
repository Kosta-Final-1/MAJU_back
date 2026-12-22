# MAJU ERD

팀 ERD(논리 모델)를 도메인별로 정리한 문서다. 컬럼명은 ERD의 논리명을 그대로 적는다.

- 실제 DB는 **PostgreSQL 17**이다. ERD 원본은 MySQL 문법(`DATETIME(6)`, 백틱)으로 작성되어 있으므로, 테이블을 만들 때는 `TIMESTAMPTZ(6)` 등 PostgreSQL 타입으로 옮긴다.
- 이미 적용된 물리 스키마는 `docs/sql/`이 기준이다. ERD와 다르면 `docs/sql/`과 코드가 우선한다.
- `PK`는 기본 키, `FK`는 외래 키다. ERD 원본에 FK 제약이 없는 컬럼도 참조 대상을 `→`로 표시했다.

## 회원

### members

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 회원번호 (PK) | BIGINT | N | | |
| 이메일 | VARCHAR(255) | N | | 이메일 형식, 로그인 시 사용 |
| 비밀번호해시 | VARCHAR(255) | N | | 원문 비밀번호 4~30자 |
| 닉네임 | VARCHAR(15) | N | | 2~15자 |
| 회원역할 | VARCHAR(255) | N | `USER` | `USER`, `ADMIN` |
| 회원상태 | VARCHAR(255) | N | `ACTIVE` | `ACTIVE`, `DRAWN` |
| 생성일시 | DATETIME(6) | N | 현재 시각 | |
| 수정일시 | DATETIME(6) | N | 현재 시각 | |
| 삭제일시 | DATETIME(6) | Y | | 탈퇴 상태가 될 때 등록 |

### 약관 동의 문서

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 동의문서번호 (PK) | BIGINT | N | | |
| 문서코드 | VARCHAR(255) | N | | |
| 문서버전 | VARCHAR(255) | N | | |
| 문서제목 | VARCHAR(255) | N | | |
| 문서내용 | TEXT | N | | |
| 필수여부 | BOOLEAN | N | | |
| 활성여부 | BOOLEAN | N | | |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |

### 약관 확인 사항

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 동의이력번호 (PK) | BIGINT | N | | |
| 동의문서번호 | BIGINT | N | | → 약관 동의 문서 |
| 회원번호 | BIGINT | N | | → members |
| 동의일시 | DATETIME(6) | N | | |
| 수정일시 | DATETIME(6) | N | 현재 시각 | |
| 동의철회일시 | DATETIME(6) | Y | | |

## 이미지

### 이미지저장 테이블

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 기억사진번호 (PK) | BIGINT | N | | |
| 파일저장경로 | VARCHAR(255) | N | | |
| 파일이름 | VARCHAR(255) | N | | |
| 파일형식 | VARCHAR(255) | N | | |
| 파일크기 | INT | N | | 최대 5MiB |
| 사진설명 | VARCHAR(255) | Y | | |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |
| 삭제일시 | DATETIME(6) | Y | | |

> 현재 구현은 `docs/sql/create_images.sql`의 `images`(`id UUID`, `owner_id`, `storage_key`)를 사용한다.

## 페르소나

### personas

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 페르소나번호 (PK) | BIGINT | N | | |
| 회원번호 | BIGINT | N | | → members |
| 페르소나정보번호 | BIGINT | N | | → 페르소나 상세정보 |
| 기억사진번호 | BIGINT | N | | → 이미지저장 테이블. 프로필 사진 |
| 페르소나상태 | VARCHAR(255) | N | `DRAFT` | `DRAFT`, `ACTIVE`, `INACTIVE` |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |
| 삭제일시 | DATETIME(6) | Y | | 값이 있으면 삭제된 것 |

### 페르소나 상세정보

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 페르소나정보번호 (PK) | BIGINT | N | | |
| 페르소나이름 | VARCHAR(255) | N | | |
| 사용자호칭 | VARCHAR(255) | N | | 페르소나가 사용자를 부르는 호칭 |
| 관계설명 | TEXT | N | | 사용자와 페르소나의 관계 |
| 성격설명 | TEXT | N | | 페르소나의 성격 설명 |
| 말투설정 | TEXT | N | | 페르소나의 말투 설명 |
| 배경설정 | TEXT | N | | 사용자와 페르소나의 배경 설명 |

### 성격/관계 카테고리

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 카테고리번호 (PK) | BIGINT | N | | |
| 카테고리명 | VARCHAR(255) | N | | |
| 설명 | VARCHAR(255) | Y | | |
| 성격/관계 | VARCHAR(255) | N | | `PERSONALITY`, `RELATIONSHIP`, `SPEECH` |

### 금지표현

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 금지표현번호 (PK) | BIGINT | N | | |
| 페르소나번호 | BIGINT | N | | → personas |
| 금지표현 | VARCHAR(255) | N | | |
| 활성여부 | BOOLEAN | N | | |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |

### 임베딩 테이블

채팅 메시지 구간을 임베딩해 저장한다.

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 임베딩번호 (PK) | INT | N | | |
| 채팅방번호 | BIGINT | N | | → chat_rooms |
| 임베딩 테이블 | VECTOR(차원 수) | N | | |
| 시작메시지번호 | INT | N | | → chat_messages |
| 종료메시지번호 | INT | N | | → chat_messages |

## 기억 및 기억일

```text
members 1 ── N 기억 정보 1 ── N 기억 카테고리
                    │
                    ├─ 1 ── N 정확한 기억   N ── 0..1 personas
                    ├─ 1 ── N 대략적인 기억 N ── 0..1 personas
                    └─ 1 ── N 채팅 기억     N ── 1    personas
```

`기억 정보` 한 행이 기억글 하나다. 정확한 기억·대략적인 기억의 행은 "어느 페르소나가, 언제"를 나타내며, 여러 페르소나가 같은 기억을 알면 행이 여러 개가 된다.

### 기억 정보

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 기억 정보 번호 (PK) | BIGINT | N | | |
| 회원번호 | BIGINT | N | | → members. 기억의 주인 |
| 기억 제목 | VARCHAR(255) | N | | |
| 기억 내용 | TEXT | N | | |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |
| 삭제일시 | DATETIME(6) | Y | | 값이 있으면 삭제된 것 |

### 기억 카테고리

기억마다 붙은 카테고리 이름이다. 선택한 값과 직접 입력한 값을 모두 저장한다. 별도의 번호 컬럼 없이 두 컬럼을 묶어 PK로 둔다.

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 기억 정보 번호 (PK, FK) | BIGINT | N | | → 기억 정보 |
| 카테고리 이름 (PK) | VARCHAR(255) | N | | 결혼, 생일, 여행, 기타, 사용자 입력 |

### 정확한 기억

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 번호 (PK) | BIGINT | N | | |
| 페르소나번호 | BIGINT | Y | | → personas. NULL이면 회원의 모든 페르소나 |
| 기억 정보 번호 | BIGINT | N | | → 기억 정보 |
| 기억 주체 | VARCHAR(255) | N | | `USER`, `PERSONA` |
| 일자 | DATE | N | | 연월일 |

### 대략적인 기억

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 번호 (PK) | BIGINT | N | | |
| 페르소나번호 | BIGINT | Y | | → personas. NULL이면 회원의 모든 페르소나 |
| 기억 정보 번호 | BIGINT | N | | → 기억 정보 |
| 기억주체 | VARCHAR(255) | N | | `USER`, `PERSONA` |
| 일자 | VARCHAR(255) | N | | 대략적인 시점 텍스트 |

### 채팅 기억

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 번호 (PK) | BIGINT | N | | |
| 페르소나번호 | BIGINT | N | | → personas |
| 기억 정보 번호 | BIGINT | N | | → 기억 정보 |
| 근거 메시지 번호 | BIGINT | N | | → chat_messages |

### 기억 구현 규칙

- `페르소나번호`가 NULL인 행은 나중에 만든 페르소나를 포함한 모든 페르소나가 안다. 주인은 `기억 정보.회원번호`로 확인한다.
- NULL은 `기억 주체`가 `USER`일 때만 허용한다. `PERSONA`에 대한 기억은 그 페르소나만 안다.
- 하나의 기억 정보는 정확한 기억과 대략적인 기억 중 한쪽에만 행을 가진다.

## 채팅

### chat_rooms

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 채팅방번호 (PK) | BIGINT | N | | |
| 페르소나번호 | BIGINT | N | | → personas |
| 상태값 | VARCHAR(255) | N | | `ACTIVE`, `INACTIVE` |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |
| 삭제일시 | DATETIME(6) | Y | | 값이 있으면 삭제된 것 |

### chat_messages

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 메시지번호 (PK) | BIGINT | N | | |
| 채팅방번호 | BIGINT | N | | → chat_rooms |
| 발신자유형 | VARCHAR(255) | N | | `USER`, `PERSONA`, `SYSTEM` |
| 메시지유형 | VARCHAR(255) | N | | `TEXT`, `IMAGE` |
| 기억사진번호 | BIGINT | Y | | `IMAGE`면 필수 |
| 메시지내용 | TEXT | Y | | `TEXT`면 필수 |
| 피드백 반영여부 | BOOLEAN | N | `FALSE` | `TRUE`면 선택된 피드백 확인 |
| 클라이언트요청식별자 | VARCHAR(36) | N | | UNIQUE. 중복 요청 방지 |
| 메시지상태 | BOOLEAN | N | `FALSE` | 정상 전송 여부 |
| 생성일시 | DATETIME(6) | N | 현재 시각 | |

### 채팅 읽음 위치

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 채팅방번호 (PK, FK) | BIGINT | N | | → chat_rooms |
| 메시지번호 (PK, FK) | BIGINT | N | | → chat_messages. 마지막으로 읽은 메시지 |

### 피드백 메시지

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 피드백 메시지 번호 (PK) | BIGINT | N | | 피드백에 따라 n개 생성 |
| 내용 | TEXT | N | | 피드백이 반영된 메시지 내용 |
| 피드백 반영사유 | TEXT | N | | |
| 생성일시 | DATETIME(6) | N | 현재 시각 | |
| 원본 메시지번호 | BIGINT | N | | → chat_messages |

### 선택된 피드백

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 피드백번호 (PK) | BIGINT | N | | |
| 피드백 메시지 번호 | BIGINT | N | | → 피드백 메시지 |
| 메시지번호 | BIGINT | N | | → chat_messages |
| 피드백 선택 사유 | TEXT | N | | |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |

## 결제 및 구독

### 구독상품

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 구독상품번호 (PK) | BIGINT | N | | |
| 상품코드 | VARCHAR(255) | N | | |
| 상품명 | VARCHAR(255) | N | | |
| 결제주기개월수 | INT | N | | |
| 가격 | DECIMAL(12,2) | N | | |
| 활성여부 | BOOLEAN | N | | |
| 페르소나생성한도 | INT | N | | 3, 5 |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |

### 구독상태

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 구독번호 (PK) | BIGINT | N | | |
| 회원번호 | BIGINT | N | | → members |
| 구독상품번호 | BIGINT | N | | → 구독상품 |
| 구독상태 | VARCHAR(255) | N | | |
| 시작일시 / 종료일시 | DATETIME(6) | N | | |
| 해지신청일시 / 해지적용일시 / 다음결제일시 | DATETIME(6) | Y | | |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |

### payments

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 결제번호 (PK) | BIGINT | N | | |
| 구독번호 | BIGINT | N | | → 구독상태 |
| 주문식별자 | VARCHAR(128) | N | | |
| 결제제공사 | VARCHAR(255) | N | | |
| 제공사결제식별자 | VARCHAR(128) | Y | | |
| 금액 | DECIMAL(12,2) | N | | |
| 결제상태 | VARCHAR(255) | N | | |
| 요청일시 | DATETIME(6) | N | | |
| 결제완료일시 | DATETIME(6) | Y | | |
| 실패코드 | VARCHAR(255) | Y | | |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |

### 취소 환불

| 컬럼 | 타입 | NULL | 기본값 | 설명 |
|---|---|---|---|---|
| 환불번호 (PK) | BIGINT | N | | |
| 결제번호 | BIGINT | N | | → payments |
| 금액 | DECIMAL(12,2) | N | | |
| 환불사유 | VARCHAR(255) | N | | |
| 환불상태 | VARCHAR(255) | N | | |
| 제공사환불식별자 | VARCHAR(128) | Y | | |
| 요청일시 | DATETIME(6) | N | | |
| 완료일시 | DATETIME(6) | Y | | |
| 생성일시 / 수정일시 | DATETIME(6) | N | 현재 시각 | |
