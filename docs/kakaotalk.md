# 카카오톡 분석·예시 채팅 API 구현 가이드

Dec 15, 2026 은

카카오톡 대화 분석은 비동기 작업(API 3개)으로, 예시 채팅은 기존 말투 미리보기 API를 동기로 확장해 구현한다. 원본 txt는 저장하지 않고, 사용자가 반영한 말투는 `persona_info`에, 반영한 기억은 `memory_info`와 `memory_embedding`에 저장한다.

## 1. 개발 전 세팅

세팅은 네 가지다. DB에 pgvector와 새 테이블을 추가하고, Spring AI를 연결하고, 비동기 실행기를 만들고, 테스트 DB를 PostgreSQL로 옮긴다.

### DB

- `docker-compose.yaml`의 이미지를 `postgres:17`에서 `pgvector/pgvector:pg17`로 바꾼다.
- `docs/sql/create`에 아래 SQL을 추가하고, compose의 초기화 목록에 다음 번호(08, 09, 10)로 연결한다.
- `memory_info.source_type`은 `docs/sql/migration`에 마이그레이션 파일로 추가하고 `create_memory.sql`도 같이 고친다.
- 초기화 SQL은 빈 볼륨에서만 실행된다. 기존 로컬 DB는 `docker compose down -v` 후 다시 띄우거나(데이터 삭제됨) SQL을 직접 실행한다.

```sql
-- 08: 벡터 확장
CREATE EXTENSION IF NOT EXISTS vector;

-- 09: 분석 작업. 원본 txt는 저장하지 않는다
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

-- 10: 기억 임베딩. 원문은 memory_info에만 있다
CREATE TABLE public.memory_embedding (
    memory_info_id BIGINT PRIMARY KEY REFERENCES public.memory_info (id),
    embedding vector(1536) NOT NULL, -- 임베딩 모델의 차원 수
    embedded_at TIMESTAMPTZ(6) NOT NULL
);
CREATE INDEX idx_memory_embedding_hnsw ON public.memory_embedding
    USING hnsw (embedding vector_cosine_ops);

-- migration: 기억 출처
ALTER TABLE public.memory_info
    ADD COLUMN source_type VARCHAR(255) NOT NULL DEFAULT 'USER',
    ADD CONSTRAINT ck_memory_info_source_type CHECK (source_type IN ('USER', 'CHAT', 'ANALYSIS'));

UPDATE public.memory_info SET source_type = 'CHAT'
WHERE id IN (SELECT memory_info_id FROM public.chat_memory);
```

동의 관련 컬럼은 두지 않는다. 약관 기능을 구현할 때 동의 이력 테이블과 함께 추가한다.

### 의존성과 설정

```groovy
implementation platform("org.springframework.ai:spring-ai-bom:<Boot 4.2 호환 2.x 버전>")
implementation 'org.springframework.ai:spring-ai-starter-model-anthropic' // 분석, 예시 채팅
implementation 'org.springframework.ai:spring-ai-starter-model-openai'    // 임베딩
implementation 'org.hibernate.orm:hibernate-vector'                       // vector 컬럼 매핑

testImplementation 'org.springframework.boot:spring-boot-testcontainers'
testImplementation 'org.testcontainers:testcontainers-postgresql' // 1.x는 org.testcontainers:postgresql
```

```properties
spring.ai.model.chat=anthropic
spring.ai.model.embedding=openai
spring.ai.anthropic.api-key=${ANTHROPIC_API_KEY}
spring.ai.anthropic.chat.options.model=claude-opus-5-5
spring.ai.openai.api-key=${OPENAI_API_KEY}
spring.ai.openai.embedding.options.model=text-embedding-3-small

spring.servlet.multipart.max-file-size=10MB
spring.servlet.multipart.max-request-size=10MB
# AI에 보낼 대상 화자의 최근 메시지 수
app.analysis.max-target-messages=500
# 반영하지 않은 분석 작업을 지우기까지의 기간
app.analysis.job-retention=7d
```

- `spring.ai.model.chat`과 `spring.ai.model.embedding`을 정해야 `ChatModel` 빈이 두 개 생기는 충돌이 없다.
- `claude-opus-5-5`는 `temperature`, `top_p`를 보내면 400 오류가 난다. 옵션에 넣지 말고, 첫 호출에서 Spring AI가 기본값을 함께 보내는지 확인한다.
- Anthropic은 임베딩 모델이 없어서 임베딩은 별도 제공사를 쓴다. 제공사는 아직 미정이다. `text-embedding-3-small`이면 1536차원이고, 바꾸면 `vector(N)`도 맞춰 바꾼다.
- API 키는 환경 변수로만 넣는다. `application.properties.example`에는 키 이름만 추가한다.
- 대화 원문과 AI 응답 원문은 로그에 남기지 않는다. 지금 `show-sql`과 Hibernate debug 로그가 켜져 있으니 원문을 담은 값을 SQL 파라미터나 로그 메시지에 넣지 않는다.

### 비동기 실행기

- `@EnableAsync`를 켜고 분석 전용 `ThreadPoolTaskExecutor` 빈(`analysisExecutor`)을 만든다. 시작값은 스레드 2개, 큐 20개다.
- 큐가 가득 차 작업을 받지 못하면 업로드 API가 503을 돌려준다.
- Redis나 메시지 큐는 쓰지 않는다. 작업 상태는 `kakao_analysis_jobs` 테이블이 들고 있다.

### 테스트 DB (팀 합의 필요)

벡터 컬럼 엔티티는 H2에서 매핑되지 않아 JPA 테스트가 시작 단계에서 모두 실패한다. 그래서 테스트 DB를 Testcontainers의 `pgvector/pgvector:pg17`로 옮기고, 임베딩 테이블도 JPA로 다룬다.

- 모든 팀원 PC와 CI에 Docker가 있어야 한다.
- `be-code-convention.md`의 "기본 애플리케이션 컨텍스트 테스트에는 테스트 전용 내장 H2를 사용한다" 문장을 바꾼다.

## 2. API

API는 5개다. 화자 목록 조회는 파일을 읽어 바로 답하고, 분석 요청·조회·반영 3개는 비동기다. 예시 채팅은 기존 말투 미리보기 API에 선택값 `analysisJobId`를 더해 동기로 처리한다. `api-spec.md`의 `analysisJobs` 경로는 기존 경로들과 같은 케밥 표기 `analysis-jobs`로 바꾼다.

| 기능 | 메서드 | 경로 | 방식 | 성공 | 오류 |
|---|---|---|---|---|---|
| 대화 화자 목록 조회 | POST | `/api/personas/{personaId}/analysis-jobs/speakers` | multipart, 동기 | 200 | 401, 404, 413, 422 |
| 카카오톡 대화 업로드·분석 요청 | POST | `/api/personas/{personaId}/analysis-jobs` | multipart, 비동기 | 202 | 400, 401, 404, 409, 413, 422, 503 |
| 분석 결과 조회 | GET | `/api/personas/{personaId}/analysis-jobs/{jobId}` | 폴링 | 200 | 401, 404 |
| 분석 결과 반영 | POST | `/api/personas/{personaId}/analysis-jobs/{jobId}/apply` | JSON | 200 | 400, 401, 404, 409 |
| 말투 미리보기 (예시 채팅 1개) | POST | `/api/personas/{personaId}/preview` | JSON, 동기 | 200 | 400, 401, 404, 409, 503 |

- **txt 있음:** 화자 목록 조회 → 화자 선택 → 업로드(202, jobId) → 2~3초마다 조회 → `COMPLETED` → 미리보기(`analysisJobId`) → 반영(apply)
- **txt 없음:** 미리보기(`analysisJobId` 없이) → 페르소나 저장

작업 상태: `PENDING` → `PROCESSING` → `COMPLETED` → `APPLIED` (실패하면 `FAILED`)

모든 API는 페르소나가 로그인한 회원의 것인지 먼저 확인한다. 다른 회원의 페르소나나 작업이면 존재를 숨기기 위해 404를 돌려준다.

### 화자 목록 조회

업로드 전에 txt 속 화자를 보여주고, 사용자가 페르소나에 해당하는 사람을 고르게 한다. 카톡 형식 파서를 서버 한 곳에만 두기 위해 프론트가 파일을 직접 읽지 않고 이 API를 쓴다.

```json
{
  "speakers": [
    { "name": "짱구", "messageCount": 52, "suggested": true },
    { "name": "남경은", "messageCount": 31, "suggested": false }
  ]
}
```

- 파일은 저장하지 않는다. 이름과 메시지 수만 돌려주고 버린다. 업로드할 때 같은 파일을 한 번 더 보낸다.
- 페르소나 이름(`persona_info.name`)과 같은 화자에 `suggested: true`를 붙여 미리 선택해 둔다. 페르소나는 "엄마"인데 카톡 이름은 "김영희"일 수 있어서, 자동으로 정하지 않고 사용자가 확인한다.
- 첫 줄의 채팅방 이름(`짱구 님과 카카오톡 대화`)은 사용자가 바꿀 수 있어 추천 근거로 쓰지 않는다.
- 인코딩 검사와 파서는 업로드 API와 같은 코드를 쓴다. 파일이 10MB를 넘으면 413, UTF-8로 읽을 수 없으면 `422 INVALID_FILE_ENCODING`, 메시지를 하나도 찾지 못하면 `422 NO_MESSAGES`다.
- 파서 규칙: 첫 메시지 앞의 줄(채팅방 이름, 저장한 날짜, 입장·안내 문구)은 버린다. "~님이 들어왔습니다", "~님이 나갔습니다" 줄은 앞 메시지에 이어 붙이지 않고 버린다. 내용이 "사진", "이모티콘", "삭제된 메시지입니다"뿐인 메시지는 메시지 수와 분석에서 뺀다.

### 업로드·분석 요청

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `file` | 파일 | 예 | 카카오톡 내보내기 `.txt`, 최대 10MB |
| `speakerName` | String | 예 | 화자 목록 조회에서 사용자가 고른 이름. txt에 찍힌 이름과 글자까지 같아야 한다 |

```json
{ "jobId": 12, "status": "PENDING" }
```

1. 같은 페르소나에 `PENDING`이나 `PROCESSING` 작업이 있으면 409를 돌려준다.
2. 파일을 메모리에서 UTF-8로 읽는다. 맨 앞 BOM은 지우고, 디코딩에 실패하면 422다. 디스크에는 쓰지 않는다.
3. 모바일·PC 내보내기 형식을 파싱한다. 화자를 못 찾거나 메시지가 너무 적으면 422다.
4. 전화번호, 이메일, 주민등록번호, 계좌·카드번호를 `[전화번호]` 같은 표시로 마스킹한다.
5. 작업을 `PENDING`으로 저장하고, 커밋이 끝난 뒤 `analysisExecutor`에 넘긴다. 큐가 가득 차면 작업을 `FAILED`로 바꾸고 503을 돌려준다.
6. 작업자는 대상 화자의 최근 메시지 500개와 그 앞뒤 상대 발화를 AI에 보내고, 결과를 `result_json`에 저장한다. 원문은 작업이 끝나면 메모리에서 사라진다.

| 상태 | 오류 코드 | 조건 |
|---|---|---|
| 400 | `INVALID_REQUEST` | 필수값 누락, 빈 파일 |
| 409 | `ANALYSIS_IN_PROGRESS` | 같은 페르소나에 진행 중인 작업이 있음 |
| 413 | | 파일이 10MB를 넘음 |
| 422 | `INVALID_FILE_ENCODING` | UTF-8로 읽을 수 없음 |
| 422 | `SPEAKER_NOT_FOUND` | `speakerName`의 발화가 없음 |
| 422 | `NOT_ENOUGH_MESSAGES` | 대상 화자의 메시지가 너무 적음 |
| 503 | `ANALYSIS_BUSY` | 분석 큐가 가득 참 |

### 분석 결과 조회

프론트는 `COMPLETED`나 `FAILED`가 될 때까지 2~3초마다 호출한다.

```json
{
  "jobId": 12,
  "status": "COMPLETED",
  "result": {
    "speechStyleSummary": "반말을 쓰고 문장을 '~거든'으로 자주 끝낸다.",
    "personalitySummary": "장난스럽고 상대를 자주 놀린다.",
    "frequentExpressions": ["ㄱㄱ", "알아서 해~"],
    "memoryCandidates": [
      {
        "index": 0,
        "title": "바다 여행",
        "content": "같이 바다에 갔다.",
        "exactDate": "2026-07-14",
        "approxDate": null,
        "categories": ["여행"]
      }
    ],
    "analyzedMessageCount": 500
  },
  "errorCode": null
}
```

- 기억 후보의 날짜는 대화 시각에서 확실하면 `exactDate`, 아니면 `approxDate`에 넣는다.
- Spring AI의 `ChatClient...call().entity(KakaoAnalysisResult.class)`로 이 구조를 바로 받는다.

### 분석 결과 반영

요청:

```json
{ "applySpeechStyle": true, "applyPersonality": false, "memoryCandidateIndexes": [0] }
```

응답:

```json
{ "jobId": 12, "status": "APPLIED", "createdMemoryIds": [31] }
```

- 상태 변경은 `UPDATE ... SET status = 'APPLIED' WHERE id = ? AND status = 'COMPLETED'`로 한다. 바뀐 행이 0개면 409다. 동시에 들어온 두 번째 요청도 이렇게 막힌다.
- 같은 트랜잭션에서 `persona_info.speech_style`, `personality_description`을 고치고, 선택한 후보를 `source_type = 'ANALYSIS'` 기억으로 만들고, `selected_result_json`을 저장한다.
- 기억의 `persona_id`는 이 페르소나로 고정한다. 임베딩은 커밋이 끝난 뒤 비동기로 만든다.
- 없는 후보 번호를 보내면 400이다.

### 말투 미리보기 (예시 채팅)

요청:

```json
{ "analysisJobId": 12 }
```

응답:

```json
{ "message": "밥은 먹었어? ㅋㅋ 난 방금 먹었거든" }
```

- `analysisJobId`는 선택이다. 없으면 `persona_info`와 기억만으로 만든다.
- 있으면 그 작업의 분석 결과를 더한다. 반영 전에도 어떻게 달라지는지 볼 수 있다. 작업이 `COMPLETED`나 `APPLIED`가 아니면 409다.
- 기억은 임베딩 검색으로 관련도가 높은 몇 개만 프롬프트에 넣는다.
- 생성한 채팅은 저장하지 않는다. AI 호출이 실패하면 503이다.

## 3. 개발 순서

AI가 없어도 되는 부분부터 만들고, AI 호출은 우리가 만든 인터페이스 뒤에 둔다. 그러면 4단계까지는 API 키 없이 가짜 AI로 개발하고 테스트할 수 있다.

1. **세팅** (1장 전부)
   - 확인: 앱이 `ddl-auto=validate`로 뜬다. `SELECT extname FROM pg_extension`에 `vector`가 나온다. 기존 테스트가 Testcontainers PostgreSQL에서 통과한다.
2. **기억 출처 추가:** `MemorySourceType` enum, `MemoryInfo`의 필드. 기존 기억 생성 메서드는 `USER`로 저장한다.
   - 확인: 기존 기억 테스트가 그대로 통과하고, 새로 만든 기억이 `USER`로 저장된다.
3. **파일 처리 클래스:** 인코딩 검사, `KakaoTxtParser`, 민감정보 마스킹. Spring에 기대지 않는 일반 클래스로 만든다.
   - 확인: 목업 txt로 단위 테스트(4장).
4. **화자 목록 API:** 컨트롤러와 서비스. 3단계의 인코딩 검사와 파서를 그대로 쓴다.
   - 확인: PC 형식 예시 파일(짱구·남경은 대화)로 화자 2명과 메시지 수가 나오고, 페르소나 이름과 같은 화자에 `suggested: true`가 붙는다. 입장·안내 문구와 "이모티콘" 줄은 화자나 메시지로 잡히지 않는다.
5. **업로드·조회 API와 비동기 처리:** `KakaoAnalysisJob` 엔티티와 저장소, 컨트롤러, 커밋 후 작업 넘기기. AI는 `KakaoAnalysisAiClient` 인터페이스의 가짜 구현을 쓴다.
   - 확인: 컨트롤러 테스트로 202, 404, 409, 413, 422와 상태 흐름 `PENDING` → `PROCESSING` → `COMPLETED`, 실패 시 `FAILED`.
6. **실제 AI 분석 연결:** Spring AI `ChatClient` 구현, 프롬프트 템플릿(`src/main/resources/prompts/kakao-analysis.st`), 구조화 출력.
   - 확인: 목업 txt를 업로드해 결과 JSON의 필드가 모두 채워지는지 수동으로 본다(4장의 품질 확인).
7. **반영 API**
   - 확인: `persona_info`가 바뀌고, 기억이 `ANALYSIS`로 만들어지고, 두 번째 반영은 409다.
8. **기억 임베딩:** `MemoryEmbedding` 엔티티(`@JdbcTypeCode(SqlTypes.VECTOR)`), 커밋 후 비동기 임베딩 이벤트, 실패분 재처리 스케줄러, 검색 쿼리.
   - 확인: 가짜 벡터를 넣고 검색 순서, 페르소나 조건(`persona_id`가 NULL인 기억 포함), 삭제된 기억 제외를 테스트한다. 기억 생성·수정 뒤 `memory_embedding` 행이 생기는지 본다.
9. **말투 미리보기 API**
   - 확인: `analysisJobId`가 있을 때와 없을 때 모두 채팅 1개가 나온다. 완료되지 않은 작업이면 409다.
10. **정리 작업:** 서버 재시작으로 멈춘 `PROCESSING` 작업을 `FAILED`로 바꾸고, `app.analysis.job-retention`이 지난 작업을 지운다. 기존 `PersonaDraftCleanupScheduler`와 같은 방식이다.
11. **문서 반영:** `api-spec.md`의 경로, 화자 목록 API, 미리보기 요청 필드, 반영 API 비고(`sourceType ANALYSIS`)를 고친다. 새 테이블은 `erd.md`에 추가한다.

패키지는 기존 도메인 구조를 따른다. `persona/analysis/`(controller, domain, dto, exception, repository, service, parser), `ai/`(채팅과 함께 쓰는 AI 모델 호출 설정), `memory/embedding/`(임베딩 엔티티, 서비스, 이벤트 리스너)로 나눈다. 카카오톡 분석 전용 AI 클라이언트, 프롬프트 처리, 결과 처리는 `persona/analysis/`에 두고, 기억 저장은 `memory`의 서비스를 호출한다.

## 4. 테스트

짱구 페르소나와 목업 카톡 txt로 확인하는 방식은 맞다. 다만 두 가지를 보완해야 한다. 테스트를 세 층으로 나눠 실제 AI 호출은 자동 테스트에서 빼고, 짱구에게 원작에 없는 말버릇을 심어야 한다.

| 층 | 대상 | AI | 언제 돌리나 | 확인할 것 |
|---|---|---|---|---|
| 단위 테스트 | 파서, 인코딩 검사, 마스킹 | 없음 | 항상 (`gradlew test`) | 메시지 수, 화자, 여러 줄 메시지, 시스템 메시지 제외, BOM, 깨진 인코딩, 마스킹 |
| API·서비스 테스트 | 화자 목록, 업로드, 조회, 반영, 미리보기 | 가짜 구현 | 항상 | 상태 코드, 작업 상태 흐름, DB 반영, 중복 반영 409 |
| 실제 AI 확인 | 분석 결과와 예시 채팅의 품질 | 실제 호출 | 수동, API 키가 있을 때만 | 결과 구조, 심어둔 말버릇과 기억이 나오는지 |

### 실제 AI 테스트를 자동 테스트에서 빼는 이유

- 호출할 때마다 비용이 나간다. 팀원마다 `gradlew test`를 돌릴 때마다 청구된다.
- 같은 입력이어도 결과 문장이 매번 다르다. 정확한 문장을 비교하는 테스트는 만들 수 없다.
- 기존 `SignupConcurrencyTest`처럼 `@EnabledIfEnvironmentVariable(named = "ANTHROPIC_API_KEY", ...)`를 붙여 키가 있을 때만 돌게 한다. 검사는 "필드가 비어 있지 않다", "심어둔 표현이 들어 있다" 수준으로 한다.

### 짱구 목업에서 주의할 점

AI는 짱구의 말투를 이미 알고 있다. 분석 결과가 잘 나와도 txt를 분석해서인지, 원래 알던 지식으로 쓴 것인지 구분할 수 없다. 그래서 원작에 없는 표식을 심어서, 그게 결과에 나오는지로 판단한다.

- **말버릇:** 예를 들어 문장 끝을 자주 "~라구윧"으로 끝내고, 웃을 때 "ㅋㅋ" 대신 "히훗"을 쓴다.
- **기억:** 예를 들어 대화 중에 "2026년 7월 14일에 같이 해운대에서 수박을 먹었다"는 일을 여러 번 언급한다.
- **확인:** `speechStyleSummary`나 `frequentExpressions`에 심어둔 말버릇이 나오고, `memoryCandidates`에 해운대 기억이 `exactDate`와 함께 나오는지 본다.
- **비교:** 미리보기를 `analysisJobId` 없이 한 번, 있이 한 번 호출한다. 두 번째 채팅에만 "~라구윧"이 나오면 분석이 반영된 것이다.
- **대사:** 목업은 저장소에 들어가니, 애니메이션 대사를 옮기지 말고 직접 쓴 문장으로 만든다.
- **이름:** `speakerName`은 txt에 찍힌 이름("짱구")과 글자까지 같아야 한다.

### 목업 파일 구성

파일은 `src/test/resources/kakao/`에 둔다. 파서용은 작게, 품질 확인용은 길게 나눈다.

| 파일 | 용도 | 크기 |
|---|---|---|
| `mobile_basic.txt` | 모바일 내보내기 형식 | 10줄 안팎 |
| `pc_basic.txt` | PC 내보내기 형식(날짜 구분선 포함) | 10줄 안팎 |
| `multiline_and_system.txt` | 여러 줄 메시지, 입장·안내 문구, "사진", "이모티콘", "삭제된 메시지입니다" | 20줄 안팎 |
| `group_chat.txt` | 3명 대화에서 `speakerName`으로 한 명만 고르기 | 20줄 안팎 |
| `sensitive.txt` | 전화번호, 이메일, 계좌번호 마스킹 | 10줄 안팎 |
| `with_bom.txt`, `euc_kr.txt` | BOM 제거, UTF-8이 아닌 파일 422 | 5줄 안팎 |
| `jjanggu_full.txt` | 실제 AI 품질 확인. 심어둔 말버릇과 기억 포함 | 짱구 메시지 300개 이상 |

내보내기 형식은 운영체제와 카카오톡 버전에 따라 다르다. 목업을 만들기 전에 팀원의 실제 대화방을 모바일(Android, iOS)과 PC에서 하나씩 내보내고, 머리글·날짜·시각 줄의 모양만 그대로 베끼고 내용은 바꾼다. 아래는 모양을 보여주기 위한 예시이며, 실제 파일로 확인해야 한다.

```text
# 모바일 (예시)
2026. 7. 14. 오후 3:12, 짱구 : 나 배고프다라구윧
2026. 7. 14. 오후 3:13, 나 : 방금 먹었잖아

# PC (예시)
--------------- 2026년 7월 14일 화요일 ---------------
[짱구] [오후 3:12] 나 배고프다라구윧
[나] [오후 3:13] 방금 먹었잖아
```
