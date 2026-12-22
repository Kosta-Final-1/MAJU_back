# 프롬프트 세트

AI 프롬프트를 세트 단위로 관리한다. 세트마다 폴더가 하나이고, 같은 파일 이름과 같은 변수를 쓴다. 그래서 설정 하나로 세트를 바꿔 끼울 수 있다.

```text
prompts/
├── README.md          # 이 문서. 모든 세트가 지켜야 할 약속
├── claude/            # Claude가 만든 세트
└── <다른 세트>/        # 다른 AI나 사람이 만든 세트. 이름은 자유
```

사용할 세트는 `app.ai.prompt.base-path`로 고른다. 환경변수 `AI_PROMPT_BASE_PATH`로 덮어쓸 수 있다.

```properties
app.ai.prompt.base-path=${AI_PROMPT_BASE_PATH:classpath:prompts/claude/}
```

## 새 세트를 만들 때

1. `prompts/` 아래에 폴더를 만들고, 아래 "파일과 변수" 표의 파일 9개를 같은 경로로 만든다.
2. 각 파일에는 표에 적힌 변수만 쓴다. 표에 없는 변수를 쓰면 렌더링할 때 예외가 난다.
3. 본문에 `{`, `}`를 글자로 쓰지 않는다. Spring AI 템플릿(StringTemplate)이 이 둘을 변수 표시로 읽는다. JSON 예시를 넣고 싶으면 중괄호 없이 풀어서 쓴다.
4. `.\gradlew test --tests "*PromptTemplateContractTest"`를 돌린다. `prompts/` 아래의 모든 세트를 찾아 같은 약속을 지키는지 검사한다.

## 파일과 변수

| 파일 | 역할 | 변수 |
|---|---|---|
| `kakao-analysis/system.md` | 말투 분석 지시 | 없음 |
| `kakao-analysis/user.md` | 분석할 메시지 | `speaker_name`, `message_count`, `messages` |
| `common/persona-profile.md` | 페르소나 설명 블록. 미리보기·채팅의 `persona_profile`로 들어간다 | `persona_name`, `user_call_name`, `relationship`, `personality`, `speech_style`, `background` |
| `persona-preview/system.md` | 예시 채팅 지시 | `persona_name`, `user_call_name`, `persona_profile` |
| `persona-preview/user.md` | 기억과 카톡 분석 결과 | `memories`, `analysis_speech_style`, `analysis_expressions` |
| `chat/system.md` | 채팅 응답 지시 | `persona_name`, `user_call_name`, `persona_profile`, `memories` |
| `chat/user.md` | 관련된 예전 대화와 사용자의 이번 메시지 | `related_context`, `current_message` |
| `chat-memory-extraction/system.md` | 기억 추출 지시 | `persona_name`, `user_call_name`, `today`, `max_memories` |
| `chat-memory-extraction/user.md` | 이미 아는 기억과 대화 기록 | `existing_memories`, `messages` |

채팅의 이전 대화(`recentMessages`)는 변수가 아니다. 코드가 `UserMessage`, `AssistantMessage` 목록으로 따로 넣는다.

## 변수에 들어가는 값의 모양

코드가 아래 모양으로 만들어 넣는다. 세트를 만들 때 이 모양을 전제로 지시를 써도 된다.

| 변수 | 모양 | 값이 없을 때 |
|---|---|---|
| `personality`, `speech_style`, `background` | 사용자가 입력한 글 그대로 | `(설정 없음)` |
| `relationship` | 카테고리 이름을 콤마로 이은 글. 예: `가족,엄마` | 필수값이라 항상 있음 |
| `messages` (카톡 분석) | 한 줄에 메시지 하나. 메시지 안의 줄바꿈은 ` / `로 바꾼다. 개인정보는 `[전화번호]` 같은 표시로 가려져 있다 | 10개 미만이면 호출하지 않음 |
| `memories` | 한 줄에 기억 하나. `- 제목: 내용 (언제: 2026-07-14, 누구의 일: 사용자)`. 누구의 일은 `사용자` 또는 `나` | `(기억 없음)` |
| `related_context` | `ChatContextResponse.contextText` 그대로. 이번 메시지와 비슷한 예전 대화 묶음 | `(없음)`. `contextText`가 빈 문자열이면 바꿔 넣는다 |
| `analysis_speech_style` | `KakaoAnalysisResult.speechStyleSummary` | `(분석 결과 없음)` |
| `analysis_expressions` | `frequentExpressions`를 `, `로 이은 글 | `(분석 결과 없음)` |
| `today` | `yyyy-MM-dd` (Asia/Seoul) | 항상 있음 |
| `max_memories` | 숫자. `app.ai.memory-extraction.max-memories` | 항상 있음 |
| `existing_memories` | 한 줄에 제목 하나. `- 제목` | `(없음)` |
| `messages` (기억 추출) | 한 줄에 메시지 하나. `[메시지번호] 2026-12-16 USER: 내용` | 호출하지 않음 |

## 변수 값을 가져오는 곳

프롬프트를 부르는 코드(각 기능의 AI 클라이언트)가 아래 도메인의 서비스에서 값을 받아 변수를 채운다. 값을 꺼내는 조회 메서드는 해당 도메인 담당이 만들고, 프롬프트용 글자로 바꾸는 일은 공용 `PersonaPromptFormatter`가 한다.

| 변수 | 가져오는 곳 | 담당 도메인 | 조회 조건 |
|---|---|---|---|
| `persona_name`, `user_call_name`, `relationship`, `personality`, `speech_style`, `background` | `PersonaInfo` | persona | 로그인한 회원의, 삭제되지 않은 페르소나 |
| `memories` | `MemoryInfo` + `ExactMemory`/`ApproxMemory` | memory | 이 페르소나의 기억 + 페르소나가 정해지지 않은(`persona_id` NULL) 사용자 기억. 삭제 제외, 최근 순 `app.ai.memory.limit`개 |
| `existing_memories` | `MemoryInfo.title` | memory | `memories`와 같은 범위. 기억 추출에서 중복을 막는 용도 |
| `speaker_name`, `message_count`, `messages` (카톡 분석) | `KakaoAnalysisServiceImpl`이 파싱·마스킹한 메시지 | persona/analysis | 대상 화자, 최근 500개 |
| `analysis_speech_style`, `analysis_expressions` | `KakaoAnalysisJob.resultJson` | persona/analysis | 요청의 `analysisJobId`. `COMPLETED`나 `APPLIED`인 작업만 |
| `related_context` | `ChatContextService.buildContext(...).contextText()` | chat | 이번 질문과 비슷한 예전 대화 묶음. Python 임베딩 서버(P-01)로 만든 벡터로 검색한다 |
| `current_message` | 사용자가 보낸 메시지 원문 | chat | |
| `messages` (기억 추출) | `chat_messages` | chat | 마지막 추출 이후 쌓인 메시지 `app.ai.memory-extraction.message-interval`개 |
| `today` | 서버 시각 | 공용 | Asia/Seoul |
| `max_memories` | `app.ai.memory-extraction.max-memories` | 공용 | |

채팅의 이전 대화(`recentMessages`)도 `ChatContextService`가 준다(chat 담당).

## 출력 형식

출력 형식은 프롬프트에 쓰지 않는다. 코드가 정한다.

| 프롬프트 | 받는 방법 |
|---|---|
| 카톡 분석 | `.entity(KakaoAnalysisResult.class)`. 필드: `speechStyleSummary`, `frequentExpressions` |
| 예시 채팅 | `.content()`. 메시지 본문 글자 |
| 채팅 응답 | `.content()`. 메시지 본문 글자 |
| 기억 추출 | `.entity(ChatMemoryExtractionResult.class)`. 필드: `memories[].title`, `content`, `categories`, `subject`, `dateText`, `sourceMessageId` |

`.entity()`는 Spring AI가 JSON 스키마 지시를 프롬프트 끝에 붙인다. 세트의 프롬프트에는 각 필드의 의미와 기준만 쓰면 된다. 필드 이름은 위와 똑같이 써야 한다.
