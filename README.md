<div align="center">

<img src="https://capsule-render.vercel.app/api?type=waving&color=0:000d24,50:1b2a5a,100:6b5bd6&height=200&section=header&text=MAJU%20Backend&fontSize=60&fontColor=ffffff&fontAlignY=38&desc=그%20사람처럼%20대화하는%20AI%20페르소나%20서비스의%20API%20서버&descSize=17&descAlignY=60&animation=fadeIn" width="100%" />

[![Java](https://img.shields.io/badge/Java_21-007396?style=flat-square&logo=openjdk&logoColor=white)](#-기술-스택)
[![Spring Boot](https://img.shields.io/badge/Spring_Boot_4.2-6DB33F?style=flat-square&logo=springboot&logoColor=white)](#-기술-스택)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL_17_+_pgvector-4169E1?style=flat-square&logo=postgresql&logoColor=white)](#-기술-스택)
[![Redis](https://img.shields.io/badge/Redis_8.2-DC382D?style=flat-square&logo=redis&logoColor=white)](#-기술-스택)
[![Backend CI](https://github.com/Kosta-Final-1/MAJU_back/actions/workflows/ci.yml/badge.svg)](https://github.com/Kosta-Final-1/MAJU_back/actions/workflows/ci.yml)

[🌐 서비스](https://majuhada.xyz) · [🏠 조직 소개](https://github.com/Kosta-Final-1) · [🎨 MAJU_front](https://github.com/Kosta-Final-1/MAJU_front)

</div>

<br/>

## 📌 소개

**MAJU_back**은 MAJU 서비스의 Spring Boot API 서버입니다.
사용자가 만든 페르소나의 성격·말투·관계·추억을 바탕으로 LLM 답장을 만들고, 회원·결제·푸시 같은 서비스 기능을 제공합니다.

- 💬 **대화** — 최근 대화와 질문에 관련된 과거 대화만 골라 LLM 문맥을 만듭니다 (pgvector 검색).
- 🗣 **말투 분석** — 카카오톡 대화 CSV를 읽어 그 사람의 말투를 페르소나에 입힙니다.
- 📅 **선톡** — 기억일에 페르소나가 먼저 말을 거는 푸시를 보냅니다.
- 💳 **구독** — 토스페이먼츠 카드 등록과 정기 결제, 환불을 처리합니다.

<br/>

## 🛠 기술 스택

| 구분 | 기술 |
|:---:|---|
| **Language / Framework** | Java 21, Spring Boot 4.2, Spring Security (OAuth2 Resource Server · JWT) |
| **Data** | Spring Data JPA, QueryDSL 5, PostgreSQL 17 + pgvector (`hibernate-vector`), Redis 8.2 (로그인 세션) |
| **AI** | Spring AI (OpenAI 호환 API) · 프롬프트는 `src/main/resources/prompts/*.md`로 관리 |
| **Embedding** | Python FastAPI 임베딩 서버 + Ollama `bge-m3` (1024차원) |
| **External** | Firebase Admin (FCM 푸시), Toss Payments, Spring Mail |
| **Ops** | Actuator · Micrometer, Prometheus · Grafana, Docker, GitHub Actions → GHCR → EC2 |
| **Test** | JUnit 5, Spring Boot Test, Bruno (API 컬렉션) |

<br/>

## 🏗 구조

```mermaid
flowchart LR
    FE["MAJU_front"] -->|REST /api| API["Spring Boot<br/>MAJU_back"]
    API --> PG[("PostgreSQL<br/>+ pgvector")]
    API --> RD[("Redis<br/>로그인 세션")]
    API -->|RestClient| EMB["embedding-server<br/>FastAPI"]
    EMB --> OL["Ollama<br/>bge-m3"]
    API -->|Spring AI| LLM["대화 LLM"]
    API --> FCM["Firebase FCM"]
    API --> TOSS["Toss Payments"]
    PROM["Prometheus"] -.->|/actuator/prometheus| API
```

### 대화 답장이 만들어지는 흐름

```mermaid
sequenceDiagram
    participant U as 사용자
    participant C as Chat API
    participant E as 임베딩 서버
    participant D as PostgreSQL(pgvector)
    participant L as LLM
    U->>C: 메시지 전송
    C->>E: 질문 임베딩 요청
    E-->>C: 1024차원 벡터
    C->>D: 최근 대화 + 관련 대화 묶음 검색
    D-->>C: 문맥
    C->>L: 페르소나 설정 + 문맥 + 질문
    L-->>C: 답장
    C-->>U: 답장 저장 후 응답
```

> 대화 묶음 벡터는 `@Scheduled` 작업이 주기적으로 갱신합니다.

<br/>

## 📂 패키지 구조

```
src/main/java/web/mvc/maju_back
├── auth            # 로그인 · 로그아웃 · 회원가입 · 이메일 인증 · 비밀번호 재설정
├── member          # 내 정보 조회 · 수정 · 비밀번호 변경 · 탈퇴
├── persona         # 페르소나 초안 · 활성화 · 미리보기 · 카카오톡 말투 분석 · 앨범
├── chat            # 채팅방 · 메시지 · 답장 후보 · 문맥 구성 · 대화 묶음 임베딩
├── memory          # 기억일 (그 사람의 날 · 나의 날)
├── notification    # FCM 푸시 기기 · 기억일 선톡
├── subscription    # 구독 상품 · 카드 등록 · 결제 · 환불
├── image           # 이미지 업로드 · 썸네일
├── email           # 메일 발송
├── security        # JWT · Redis 세션 검증
└── common          # 공통 응답 · 예외 · 로깅
```

| 폴더 | 내용 |
|---|---|
| `src/main/resources/prompts` | LLM 프롬프트 (채팅 답장, 답장 후보, 말투 분석, 미리보기, 기억일 푸시) |
| `embedding-server` | 임베딩 서버 (FastAPI, Docker Compose) |
| `monitoring` | Prometheus · Grafana 설정 |
| `docs/sql` | 테이블 생성 · 마이그레이션 · 롤백 SQL |
| `docs/bruno` | Bruno API 컬렉션 |

<br/>

## 🔌 API 개요

모든 API는 `/api`로 시작하며, REST JSON · kebab-case 경로 · camelCase 필드를 따릅니다.

| 도메인 | 기본 경로 | 주요 기능 |
|---|---|---|
| 인증 | `/api/auth` | 회원가입, 이메일 중복 확인, 로그인, 로그아웃 |
| 이메일 인증 | `/api/auth/email-verifications` | 인증 메일 발송, 인증 확인 |
| 비밀번호 재설정 | `/api/auth/password-resets` | 재설정 메일 발송, 재설정 확인 |
| 회원 | `/api/members` | 내 정보 조회 · 수정, 비밀번호 변경, 탈퇴 |
| 페르소나 | `/api/personas` | 초안 생성 · 수정, 미리보기, 활성화, 목록 · 상세, 프로필 사진, 앨범 |
| 페르소나 분류 | `/api/persona-categories` | 관계 · 성격 칩 목록 |
| 말투 분석 | `/api/analysis-jobs` | 카카오톡 CSV 화자 목록, 분석 작업 생성 · 조회 |
| 채팅 | `/api/chat-rooms` | 채팅방, 메시지 전송 · 조회 · 검색 · 삭제 · 재시도, 읽음, 답장 다시 만들기 · 선택 · 피드백, 배경 |
| 기억일 | `/api/memories` | 그 사람의 날 · 나의 날 등록 · 조회 · 수정 · 삭제 |
| 푸시 기기 | `/api/push-devices` | FCM 토큰 등록 · 삭제 |
| 구독 | `/api/subscription-products`, `/api/subscriptions`, `/api/payments` | 상품 조회, 카드 등록 준비 · 구독, 해지, 결제 내역, 환불 |
| 이미지 | `/api/images` | 업로드, 원본 · 썸네일 조회, 교체, 삭제 |
| 상태 | `/api/health` | 서버 상태 확인 |

> 요청 · 응답 예시는 [`docs/bruno`](docs/bruno) 컬렉션과 [API 작성 양식](docs/api-spec-format.md)을 참고하세요.

<br/>

## 🚀 실행하기

### 사전 요구사항

- JDK 21
- PostgreSQL 17 + pgvector 확장
- Redis 8.2.13
- (채팅 문맥 검색을 쓸 때) Docker, Ollama `bge-m3`

### 1. 설정 파일 만들기

```bash
cp src/main/resources/application.properties.example src/main/resources/application.properties
```

`application.properties`는 Git에 올리지 않습니다. 실제 값은 팀에 문의해 주세요.

| 환경 변수 | 설명 |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL 접속 정보 |
| `REDIS_HOST`, `REDIS_PORT`, `REDIS_USERNAME`, `REDIS_PASSWORD` | 세션용 Redis 접속 정보 |
| `JWT_SECRET_BASE` | JWT 서명 키 |
| `EMBEDDING_BASE_URL` | 임베딩 서버 주소 (기본 `http://localhost:8000`) |
| `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | 메일 발송 계정 |
| `APP_EMAIL_VERIFICATION_HMAC_KEY` | 이메일 인증 코드 서명 키 |
| `APP_TOSS_SECRET_KEY`, `APP_BILLING_ENCRYPTION_KEY` | 토스페이먼츠 시크릿 키, 빌링 키 암호화 키 |
| `MANAGEMENT_SERVER_PORT` | Actuator 포트 (기본 `8081`) |

### 2. DB 테이블 만들기

새 DB라면 [`docs/sql/create`](docs/sql/create)의 SQL로 테이블을 만듭니다.

### 3. Redis 실행

```bash
docker run -d --name maju-redis -p 127.0.0.1:6379:6379 \
  -v maju-session-82-local:/data redis:8.2.13 \
  redis-server --aclfile /data/maju-users.acl --save "" --appendonly no --maxmemory-policy noeviction
```

볼륨에 ACL 파일(`maju-users.acl`)이 있어야 합니다. 세션 저장 방식과 운영 주의사항은 [Redis 세션 운영 · 배포 가이드](docs/redis-session-deploy.md)를 참고하세요.

### 4. 임베딩 서버 실행 (선택)

```bash
cd embedding-server
cp .env.example .env   # OLLAMA_BASE_URL 등 채우기
docker compose up -d
```

### 5. 서버 실행

```bash
./gradlew bootRun     # http://localhost:8080
./gradlew test        # 테스트
```

<br/>

## 🔄 CI/CD

| 워크플로 | 시점 | 내용 |
|---|---|---|
| [Backend CI](.github/workflows/ci.yml) | `dev` · `main` 대상 PR, `dev` 머지 | Gradle 테스트 · 빌드, 백엔드 · 임베딩 서버 이미지 빌드 확인 |
| [Backend CD](.github/workflows/cd.yml) | `main` 머지 | jar 빌드 → GHCR 이미지 → EC2 배포 |
| [Embedding Server CD](.github/workflows/cd-embedding.yml) | `main` 머지 | 임베딩 서버 컨테이너 배포 |

<br/>

## 🤝 협업 규칙

- **브랜치:** `type/MAJU-번호-작업` (예: `feat/MAJU-19-persona-create`) → `dev`로 PR
- **커밋:** `feat: ...`, `fix: ...`, `refactor: ...` 형식. 아래 훅을 켜면 브랜치의 Jira 키(`MAJU-번호`)가 자동으로 붙습니다.
  ```bash
  git config core.hooksPath .githooks
  ```
- **리뷰:** CodeRabbit 자동 리뷰 + 팀원 리뷰

<br/>

## 📚 문서

| 문서 | 내용 |
|---|---|
| [BE 코드 컨벤션](docs/be-code-convention.md) | 패키지 · 네이밍 · DTO 규칙 |
| [API 작성 양식](docs/api-spec-format.md) | API 명세 작성 방법 |
| [Redis 세션 운영 · 배포 가이드](docs/redis-session-deploy.md) | 세션 저장 방식, SQL → Redis 전환 · 롤백 절차 |
| [로깅 흐름과 AOP](docs/logging-flow-and-aop.md) | 요청 · 응답 로깅 구조 |
| [이메일 인증](docs/MAJU-179-email-verification.md) | 이메일 인증 설계 |
| [모니터링](monitoring/README.md) | Prometheus · Grafana 구성 |

<br/>

<div align="center">

<img src="https://capsule-render.vercel.app/api?type=waving&color=0:6b5bd6,50:1b2a5a,100:000d24&height=100&section=footer" width="100%" />

**KOSTA Final Project · Team 1**

</div>
