# 페르소나 예시 채팅 API 구현 계획 (MAJU-32)

페르소나를 ACTIVE로 바꾸기 직전 화면에서, 초안 설정으로 만든 예시 채팅 1~2개와 성격·말투 키워드를 보여 주는 API다. "다시 생성"을 누르면 같은 API를 다시 호출해 새 채팅을 받는다.

## 0. 화면과 흐름

```text
[초안 작성/수정]  PATCH /api/personas/drafts/{id}        ← 폼 내용을 먼저 저장
        ↓
[예시 채팅 화면]  POST /api/personas/drafts/{id}/preview  ← 채팅 1~2개 + 키워드
        ↓ (다시 생성 = 같은 요청 다시 호출)
[생성 완료]       POST /api/personas/drafts/{id}/activate
```

화면 요소:
- 말풍선 1~2개: "지우야 밥은 먹었어?" 같은 페르소나의 첫 메시지
- 키워드 칩: "반말", "다정한" 같은 말투·성격

## 1. 결정한 것

| # | 결정 | 이유 |
|---|---|---|
| 1 | 페르소나 정보는 요청 본문이 아니라 DB의 **초안**에서 읽는다 | 프론트는 이미 `PATCH /drafts/{id}`로 저장한다. 본문으로 받으면 검증 규칙을 한 번 더 만들어야 하고, 미리보기와 실제 저장값이 달라질 수 있다 |
| 2 | 경로는 `/api/personas/drafts/{personaId}/preview` | ACTIVE 전에만 쓰는 API라 기존 `drafts/{id}`, `drafts/{id}/activate`와 같은 묶음에 둔다. `api-spec.md`의 `/api/personas/{personaId}/preview`를 이 경로로 고친다 |
| 3 | 생성한 채팅은 저장하지 않는다 | 확인용 샘플이다. "다시 생성"은 상태 없이 같은 요청을 다시 보내면 된다 |
| 4 | AI 출력은 `.entity(PersonaPreviewResult.class)`로 받는다 | 채팅이 2개라 `.content()` 글자를 나누는 것보다 목록으로 받는 편이 안전하다 |
| 5 | LLM 호출은 트랜잭션 밖에서 한다 | 기존 `personaService.getDraft(...)`(readOnly 트랜잭션)로 초안 DTO를 받은 뒤, 트랜잭션 없는 서비스에서 AI를 부른다. 몇 초 걸리는 호출 동안 DB 커넥션을 잡지 않는다 |
| 6 | 키워드는 AI가 만들지 않는다 | 화면의 칩은 "사용자가 고른 설정"이어야 한다. AI가 지어내면 채팅과 칩이 따로 놀 수 있다. 출처는 2장 참고 |

## 2. 키워드(칩) 출처 — A안으로 결정

현재 초안에는 키워드 목록 필드가 없고 `personalityDescription`, `speechStyle` 글자만 있다.

| 안 | 방법 | 장단점 |
|---|---|---|
| **A (추천)** | 초안의 `personalityDescription`, `speechStyle`을 `,`로 잘라 칩으로 돌려준다 | 프론트가 칩 선택값을 `relationshipDescription`처럼 콤마로 이어 저장한다면 가장 단순하다. 자유 입력 문장이 들어 있으면 칩이 길어진다 |
| B | `analysisJobId`가 오면 분석 결과의 `personalityKeywords`, `speechStyleKeywords`를 쓴다 | 사용자가 폼에서 고친 내용이 반영되지 않는다. 카톡 없이 만든 페르소나는 칩이 없다 |
| C | 칩은 프론트가 이미 가진 값으로 그리고, API는 채팅만 돌려준다 | 서버는 가장 단순. 대신 응답에 키워드가 없다 |

→ **A안으로 정했다.** 초안의 `personalityDescription`, `speechStyle`을 `,`로 자르고, 앞뒤 공백을 지우고, 빈 값은 뺀다. 값이 없으면 빈 목록이다.

## 3. API

### 요청

`POST /api/personas/drafts/{personaId}/preview`, Bearer JWT

```json
{ "analysisJobId": 12 }
```

| 필드 | 필수 | 설명 |
|---|---|---|
| `analysisJobId` | 선택 | 카톡 분석을 거쳤으면 보낸다. 분석 결과의 `speechStyleSummary`, `frequentExpressions`를 프롬프트에 더해 말버릇이 살아나게 한다. 본문 없이 보내도 된다 |

### 응답 `200`

```json
{
  "messages": [
    "지우야 밥은 먹었어?",
    "오늘 날씨 춥다던데 따뜻하게 입고 나가 ㅎㅎ"
  ],
  "personalityKeywords": ["다정한"],
  "speechStyleKeywords": ["반말"]
}
```

### 오류

| 상태 | 코드 | 경우 |
|---|---|---|
| 400 | `INVALID_REQUEST` | 경로 ID나 본문 형식이 잘못됨 |
| 401 | `UNAUTHORIZED` | 토큰 없음, 비활성 회원 |
| 404 | `PERSONA_DRAFT_NOT_FOUND` | 없거나 남의 것이거나 이미 ACTIVE·만료된 초안 (기존 `getDraft`와 같음) |
| 404 | `JOB_NOT_FOUND` | `analysisJobId`가 없거나 남의 작업 |
| 409 | `ANALYSIS_NOT_COMPLETED` | 작업이 `COMPLETED`가 아님 |
| 503 | `PREVIEW_GENERATION_FAILED` | AI 호출 실패, 쓸 수 있는 채팅이 0개 |

## 4. 클래스 구성

`persona` 패키지 안에 둔다. 카톡 분석(`persona/analysis/ai`)과 같은 모양을 따른다.

```text
persona/
├── controller/PersonaController            # 엔드포인트 1개 추가
├── controller/PersonaExceptionHandler      # 404·409·503 처리 추가
├── preview/ai/PersonaPreviewClient         # 인터페이스 (테스트에서 가짜로 바꿔 끼움)
├── preview/ai/SpringAiPersonaPreviewClient # ChatClient 호출 구현
├── service/PersonaPreviewService           # 트랜잭션 없음. 초안 조회 → 분석 결과 조회 → AI 호출 → 응답 조립
├── dto/PersonaPreviewRequest               # analysisJobId (nullable)
├── dto/PersonaPreviewResponse              # messages, personalityKeywords, speechStyleKeywords
├── dto/PersonaPreviewResult                # AI 출력: List<String> messages
└── exception/PreviewGenerationFailedException, AnalysisNotCompletedException 등
resources/prompts/persona-preview/
├── system.md
└── user.md
```

### PersonaPreviewService 흐름

```text
1. draft = personaService.getDraft(memberId, personaId)       # 소유·상태·만료 검사 재사용, readOnly 트랜잭션
2. analysis = analysisJobId 있으면
       kakaoAnalysisJobRepository.findByIdAndMemberId(...)     # 없으면 404
       status != COMPLETED 이면 409
       → job.getResultJson()
3. result = previewClient.generate(draft, analysis)            # 트랜잭션 밖. 예외 → 503
4. messages = 앞뒤 공백·따옴표 제거, 빈 값 제거, 최대 2개    # 0개면 503
5. keywords = draft의 personality/speechStyle을 ","로 분리     # 2장 A안
6. PersonaPreviewResponse 반환
```

- 분석 작업은 이제 페르소나와 연결돼 있지 않다(`b4baf54`에서 `persona_id` 제거). 그래서 회원 소유만 확인한다.
- `APPLIED` 상태는 없어졌으므로(`f6cc3fd`) `COMPLETED`만 허용한다.

## 5. 프롬프트

`docs/prompt-plan.md` 5장을 기준으로 하되, 채팅 수를 1개 → 1~2개로 바꾼다.

**system.md**
- 역할: 너는 아래 설정의 인물이다. 사용자 `{user_call_name}`에게 먼저 보내는 메신저 메시지를 쓴다.
- 맥락: 사용자가 저장 전에 말투가 맞는지 확인하는 화면이다. 호칭·말투·성격이 드러나야 한다.
- 기준: 메시지 1~2개, 각 1~2문장. 2개면 한 사람이 이어 보내는 것처럼 자연스럽게 잇는다.
- 말투 우선순위: 카톡 분석 결과 > `speechStyle` > 관계에서 자연스러운 말투.
- 금지: AI라고 말하기, 설정에 없는 구체적 사건 지어내기, 메시지 외의 설명.
- 예시는 넣지 않는다. 예시 문장 구조를 베껴서 페르소나가 달라도 비슷해진다(prompt-plan 5장 ④).

**user.md 변수**

| 변수 | 값 | 없을 때 |
|---|---|---|
| `persona_name`, `user_call_name`, `relationship` | 초안 값 | 필수라 항상 있음 |
| `personality`, `speech_style`, `background` | 초안 값 | `(설정 없음)` |
| `analysis_speech_style` | `speechStyleSummary` | `(분석 결과 없음)` |
| `analysis_expressions` | `frequentExpressions`를 `, `로 연결 | `(분석 결과 없음)` |

- 본문에 `{`, `}`를 글자로 쓰지 않는다(StringTemplate).
- 사용자 입력값은 user 쪽에만 넣어 지시문처럼 읽히지 않게 한다.

### 다시 생성했는데 비슷한 채팅이 나올 때

- 1차: temperature를 0.8~0.9로 둔다(`ChatOptions`로 이 호출에만 지정).
- 그래도 비슷하면 2차로 요청에 `previousMessages`(선택)를 받아 "이것과 다른 주제로"를 user에 덧붙인다. 처음에는 만들지 않는다.

## 6. 범위에서 뺀 것

| 항목 | 이유 |
|---|---|
| 기억 반영 | 이 화면은 말투를 확인하는 용도라 기억은 넣지 않기로 했다. ACTIVE 전 초안에는 보통 기억도 아직 없다 |
| 다시 생성 횟수 제한 | 호출마다 비용이 든다. 필요하면 회원별 분당 N회 제한을 나중에 붙인다 |
| 응답 스트리밍 | 1~2문장이라 동기 응답으로 충분하다 |

## 7. 작업 순서

1. **DTO·예외·오류 코드** — `PersonaPreviewRequest/Response/Result`, `PersonaErrorCode`에 3개 추가, `PersonaExceptionHandler` 처리 추가
   - 확인: 컴파일, 기존 페르소나 테스트 통과
2. **AI 클라이언트 인터페이스 + 서비스** — 가짜 클라이언트로 흐름 완성
   - 확인: `PersonaPreviewServiceTest`(Mockito) — 분석 없이/있이, 미완료 작업 409, 남의 작업 404, AI 예외 503, 빈 메시지 제거·2개 자르기·0개 503, 키워드 분리(빈 값·공백)
3. **컨트롤러 엔드포인트**
   - 확인: `PersonaPreviewApiTest`(MockMvc + `@MockitoBean` 클라이언트) — 200 JSON 구조, 본문 없음 허용, 401, ACTIVE 페르소나 404, 잘못된 ID 400
4. **프롬프트 파일 + `SpringAiPersonaPreviewClient`**
   - 확인: API 키가 있을 때만 도는 수동 테스트. 짱구 목업으로 `analysisJobId` 없이/있이 호출해 두 번째에만 심어둔 말버릇("~라구윧")이 나오는지, "다시 생성" 3회에 서로 다른 채팅이 나오는지 본다
5. **문서** — `api-spec.md` 경로·응답 수정, `docs/bruno`에 요청 예시 추가

## 8. 정해 줘야 할 것

| # | 질문 | 제안 |
|---|---|---|
| 1 | 채팅 개수를 항상 2개로 고정할지, 1~2개로 둘지 | 1~2개 (자연스러움 우선) |
| 2 | ACTIVE 이후 설정 화면에서도 미리보기가 필요한지 | 지금은 초안만. 필요하면 `/api/personas/{id}/preview`를 따로 연다 |

정한 것: 칩 출처는 A안(2장), 기억은 넣지 않는다(6장).
