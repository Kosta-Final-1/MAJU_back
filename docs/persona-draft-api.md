# 페르소나 초안 API 명세서

## API 명세 기본 정보

| 도메인 | HTTP 메서드 | 기능명 | API Path | 요청/응답 | 비고 |
| --- | --- | --- | --- | --- | --- |
| 페르소나 | `POST` | 새 초안 생성 | `/api/personas` | Bearer JWT + JSON / `201`, `400`, `401` | JSON 요청으로 새 DRAFT 저장 |
| 페르소나 | `GET` | 내 초안 목록 조회 | `/api/personas/drafts` | Bearer JWT / `200`, `401` | 본인의 미만료 DRAFT 목록 |
| 페르소나 | `GET` | 초안 상세 조회 | `/api/personas/drafts/{personaId}` | Bearer JWT / `200`, `400`, `401`, `404` | 본인 초안의 저장 내용 복원 |
| 페르소나 | `PATCH` | 초안 수정 | `/api/personas/drafts/{personaId}` | Bearer JWT + JSON / `200`, `400`, `401`, `404` | 폼 전체 저장 및 수정 시각 갱신 |
| 페르소나 | `POST` | 초안 활성화 | `/api/personas/drafts/{personaId}/activate` | Bearer JWT / `200`, `400`, `401`, `404` | 같은 ID의 상태를 ACTIVE로 전환 |

마지막 수정 시각부터 기본 7일이 지난 초안은 목록과 이어쓰기 대상에서 제외됩니다. 정리 작업은 기본 1시간 간격으로 실행되며 두 값은 서버 설정에서 변경할 수 있습니다. 관계 선택 목록은 `GET /api/persona-categories`에서 조회할 수 있습니다. 프론트는 관계·성격·말투의 선택값을 필드별로 콤마로 연결해 전송합니다. 선택값 자체에는 구분자로 쓰는 콤마를 넣지 않습니다.

## 새 초안 생성

`POST /api/personas`

### 목적

- 작성 폼을 저장해 새 페르소나를 `DRAFT`로 생성합니다. 응답의 `personaId`를 이후 수정과 활성화에 사용합니다.
- 유효한 생성 요청마다 새 초안이 저장됩니다. 생성 응답을 받지 못했다면, 다시 생성하기 전에 내 초안 목록에서 저장 결과를 확인할 수 있습니다.

### Headers

| 항목 | 예시 값 | 필수 | 설명 |
| --- | --- | --- | --- |
| `Authorization` | `Bearer <accessToken>` | 예 | 인증된 회원의 요청 |
| `Content-Type` | `application/json` | 예 | JSON 요청 본문 |

### Query Parameters

| 항목 | 타입 | 필수 | 예시 값 | 설명 |
| --- | --- | --- | --- | --- |
| 없음 | — | — | — | — |

### Request

```json
{
  "name": "코코",
  "userCallName": "친구",
  "relationshipDescription": "친구,동료",
  "personalityDescription": "다정함,호기심 많음",
  "speechStyle": "반말,따뜻하게",
  "backgroundRules": "사용자와 같은 동네에 산다."
}
```

| 필드 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| `name` | String | 예 | 페르소나 이름. 공백만 있는 값은 허용하지 않으며 최대 30 유니코드 코드 포인트입니다. |
| `userCallName` | String | 예 | 사용자를 부르는 호칭. 공백만 있는 값은 허용하지 않으며 최대 30 유니코드 코드 포인트입니다. |
| `relationshipDescription` | String | 예 | 콤마로 연결한 관계 선택값. 공백만 있는 값은 허용하지 않으며 최대 1,000 유니코드 코드 포인트입니다. |
| `personalityDescription` | String | 아니요 | 콤마로 연결한 성격 선택값. 최대 1,000 유니코드 코드 포인트이며 생략하거나 `null`이면 `null`로 저장합니다. |
| `speechStyle` | String | 아니요 | 콤마로 연결한 말투 선택값. 최대 1,000 유니코드 코드 포인트이며 생략하거나 `null`이면 `null`로 저장합니다. |
| `backgroundRules` | String | 아니요 | 배경 설정. 최대 1,000 유니코드 코드 포인트이며 생략하거나 `null`이면 `null`로 저장합니다. |

### Response

**`201 Created`**

```json
{
  "personaId": 42,
  "status": "DRAFT",
  "createdAt": "2026-12-11T12:30:00+09:00"
}
```

**데이터 설명**

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `personaId` | Number | 생성된 페르소나 ID |
| `status` | String | 생성 직후 `DRAFT` |
| `createdAt` | String | 생성 시각. 한국 시간 오프셋을 포함한 ISO 8601 문자열 |

`Location` 응답 헤더에 `/api/personas/{personaId}`를 반환합니다. 초안 상세 조회는 아래의 `GET /api/personas/drafts/{personaId}`를 사용합니다.

### Error Case

**Case 1 · `400 Bad Request` — JSON 파싱 또는 본문 검증 실패**

```json
{
  "code": "INVALID_REQUEST",
  "message": "요청 내용을 확인해 주세요.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

**Case 2 · `401 Unauthorized` — 토큰이 없거나 유효하지 않음 또는 쓰기 시점에 회원이 비활성 상태임**

```json
{
  "code": "UNAUTHORIZED",
  "message": "유효한 Access Token이 필요합니다.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

## 내 초안 목록 조회

`GET /api/personas/drafts`

### 목적

- 이어쓰기 화면에 인증된 회원의 미만료 `DRAFT`를 표시합니다. 최근 수정 시각 내림차순이며 시각이 같으면 ID가 큰 항목부터 반환합니다.

### Headers

| 항목 | 예시 값 | 필수 | 설명 |
| --- | --- | --- | --- |
| `Authorization` | `Bearer <accessToken>` | 예 | 인증된 회원의 요청 |

### Query Parameters

| 항목 | 타입 | 필수 | 예시 값 | 설명 |
| --- | --- | --- | --- | --- |
| 없음 | — | — | — | — |

### Request

요청 본문 없음

### Response

**`200 OK`**

```json
[
  {
    "personaId": 42,
    "name": "코코",
    "updatedAt": "2026-12-11T12:40:00+09:00"
  }
]
```

**데이터 설명**

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `personaId` | Number | 페르소나 ID |
| `name` | String | 페르소나 이름 |
| `updatedAt` | String | 마지막 수정 시각. 한국 시간 오프셋을 포함한 ISO 8601 문자열 |

조회 결과가 없으면 빈 배열 `[]`을 반환합니다.

### Error Case

**Case 1 · `401 Unauthorized` — 토큰이 없거나 유효하지 않음**

```json
{
  "code": "UNAUTHORIZED",
  "message": "유효한 Access Token이 필요합니다.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

## 초안 상세 조회

`GET /api/personas/drafts/{personaId}`

### 목적

- 선택한 초안의 저장 내용을 조회해 이어쓰기 폼을 복원합니다.

### Headers

| 항목 | 예시 값 | 필수 | 설명 |
| --- | --- | --- | --- |
| `Authorization` | `Bearer <accessToken>` | 예 | 인증된 회원의 요청 |

### Query Parameters

| 항목 | 타입 | 필수 | 예시 값 | 설명 |
| --- | --- | --- | --- | --- |
| 없음 | — | — | — | — |

### Path Parameters

| 항목 | 타입 | 필수 | 예시 값 | 설명 |
| --- | --- | --- | --- | --- |
| `personaId` | Number (Long) | 예 | `42` | 조회·수정·활성화할 페르소나 ID |

### Request

요청 본문 없음

### Response

**`200 OK`**

```json
{
  "personaId": 42,
  "status": "DRAFT",
  "name": "코코",
  "userCallName": "친구",
  "relationshipDescription": "친구,동료",
  "personalityDescription": "다정함,호기심 많음",
  "speechStyle": "반말,따뜻하게",
  "backgroundRules": "사용자와 같은 동네에 산다.",
  "updatedAt": "2026-12-11T12:40:00+09:00"
}
```

**데이터 설명**

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `personaId` | Number | 페르소나 ID |
| `status` | String | 현재 상태 |
| `name` | String | 페르소나 이름 |
| `userCallName` | String | 페르소나가 사용자를 부르는 호칭 |
| `relationshipDescription` | String | 저장된 관계 문자열. 콤마로 구분 |
| `personalityDescription` | String 또는 null | 저장된 성격 문자열. 콤마로 구분 |
| `speechStyle` | String 또는 null | 저장된 말투 문자열. 콤마로 구분 |
| `backgroundRules` | String 또는 null | 배경 설정 |
| `updatedAt` | String | 마지막 수정 시각. 한국 시간 오프셋을 포함한 ISO 8601 문자열 |

### Error Case

**Case 1 · `400 Bad Request` — 경로의 personaId가 숫자로 변환되지 않거나 Long 범위를 초과함**

```json
{
  "code": "INVALID_REQUEST",
  "message": "요청 내용을 확인해 주세요.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

**Case 2 · `401 Unauthorized` — 토큰이 없거나 유효하지 않음**

```json
{
  "code": "UNAUTHORIZED",
  "message": "유효한 Access Token이 필요합니다.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

**Case 3 · `404 Not Found` — 초안이 없거나, 다른 회원 소유이거나, 삭제·만료되었거나, 상태가 DRAFT가 아님**

```json
{
  "code": "PERSONA_DRAFT_NOT_FOUND",
  "message": "이어 쓸 수 있는 초안을 찾을 수 없습니다.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

## 초안 수정

`PATCH /api/personas/drafts/{personaId}`

### 목적

- 기존 초안의 ID와 `DRAFT` 상태를 유지하면서 편집 폼 전체를 저장합니다. 마지막 수정 시각을 갱신해 보관 기간을 다시 계산합니다.

### Headers

| 항목 | 예시 값 | 필수 | 설명 |
| --- | --- | --- | --- |
| `Authorization` | `Bearer <accessToken>` | 예 | 인증된 회원의 요청 |
| `Content-Type` | `application/json` | 예 | JSON 요청 본문 |

### Query Parameters

| 항목 | 타입 | 필수 | 예시 값 | 설명 |
| --- | --- | --- | --- | --- |
| 없음 | — | — | — | — |

### Path Parameters

| 항목 | 타입 | 필수 | 예시 값 | 설명 |
| --- | --- | --- | --- | --- |
| `personaId` | Number (Long) | 예 | `42` | 조회·수정·활성화할 페르소나 ID |

### Request

```json
{
  "name": "코코",
  "userCallName": "친구",
  "relationshipDescription": "친구,동료",
  "personalityDescription": "다정함,호기심 많음",
  "speechStyle": "반말,밝게",
  "backgroundRules": "사용자와 같은 동네에 산다."
}
```

| 필드 | 타입 | 필수 | 설명 |
| --- | --- | --- | --- |
| `name` | String | 예 | 페르소나 이름. 공백만 있는 값은 허용하지 않으며 최대 30 유니코드 코드 포인트입니다. |
| `userCallName` | String | 예 | 사용자를 부르는 호칭. 공백만 있는 값은 허용하지 않으며 최대 30 유니코드 코드 포인트입니다. |
| `relationshipDescription` | String | 예 | 콤마로 연결한 관계 선택값. 공백만 있는 값은 허용하지 않으며 최대 1,000 유니코드 코드 포인트입니다. |
| `personalityDescription` | String | 아니요 | 콤마로 연결한 성격 선택값. 최대 1,000 유니코드 코드 포인트이며 생략하거나 `null`이면 `null`로 저장합니다. |
| `speechStyle` | String | 아니요 | 콤마로 연결한 말투 선택값. 최대 1,000 유니코드 코드 포인트이며 생략하거나 `null`이면 `null`로 저장합니다. |
| `backgroundRules` | String | 아니요 | 배경 설정. 최대 1,000 유니코드 코드 포인트이며 생략하거나 `null`이면 `null`로 저장합니다. |

### Response

**`200 OK`**

```json
{
  "personaId": 42,
  "status": "DRAFT",
  "name": "코코",
  "userCallName": "친구",
  "relationshipDescription": "친구,동료",
  "personalityDescription": "다정함,호기심 많음",
  "speechStyle": "반말,밝게",
  "backgroundRules": "사용자와 같은 동네에 산다.",
  "updatedAt": "2026-12-11T12:45:00+09:00"
}
```

**데이터 설명**

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `personaId` | Number | 페르소나 ID |
| `status` | String | 현재 상태 |
| `name` | String | 페르소나 이름 |
| `userCallName` | String | 페르소나가 사용자를 부르는 호칭 |
| `relationshipDescription` | String | 저장된 관계 문자열. 콤마로 구분 |
| `personalityDescription` | String 또는 null | 저장된 성격 문자열. 콤마로 구분 |
| `speechStyle` | String 또는 null | 저장된 말투 문자열. 콤마로 구분 |
| `backgroundRules` | String 또는 null | 배경 설정 |
| `updatedAt` | String | 마지막 수정 시각. 한국 시간 오프셋을 포함한 ISO 8601 문자열 |

저장할 폼의 전체 값을 전송합니다. 생략한 선택 필드의 기존 값은 `null`로 바뀝니다.

### Error Case

**Case 1 · `400 Bad Request` — 경로 ID 변환, JSON 파싱 또는 본문 검증 실패**

```json
{
  "code": "INVALID_REQUEST",
  "message": "요청 내용을 확인해 주세요.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

**Case 2 · `401 Unauthorized` — 토큰이 없거나 유효하지 않음 또는 쓰기 시점에 회원이 비활성 상태임**

```json
{
  "code": "UNAUTHORIZED",
  "message": "유효한 Access Token이 필요합니다.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

**Case 3 · `404 Not Found` — 초안이 없거나, 다른 회원 소유이거나, 삭제·만료되었거나, 상태가 DRAFT가 아님**

```json
{
  "code": "PERSONA_DRAFT_NOT_FOUND",
  "message": "이어 쓸 수 있는 초안을 찾을 수 없습니다.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

## 초안 활성화

`POST /api/personas/drafts/{personaId}/activate`

### 목적

- 본인의 미만료 초안을 같은 `personaId`로 `ACTIVE` 상태로 전환합니다. 활성화된 페르소나는 초안 목록에서 제외됩니다.

### Headers

| 항목 | 예시 값 | 필수 | 설명 |
| --- | --- | --- | --- |
| `Authorization` | `Bearer <accessToken>` | 예 | 인증된 회원의 요청 |

### Query Parameters

| 항목 | 타입 | 필수 | 예시 값 | 설명 |
| --- | --- | --- | --- | --- |
| 없음 | — | — | — | — |

### Path Parameters

| 항목 | 타입 | 필수 | 예시 값 | 설명 |
| --- | --- | --- | --- | --- |
| `personaId` | Number (Long) | 예 | `42` | 조회·수정·활성화할 페르소나 ID |

### Request

요청 본문 없음

### Response

**`200 OK`**

```json
{
  "personaId": 42,
  "status": "ACTIVE",
  "name": "코코",
  "userCallName": "친구",
  "relationshipDescription": "친구,동료",
  "personalityDescription": "다정함,호기심 많음",
  "speechStyle": "반말,밝게",
  "backgroundRules": "사용자와 같은 동네에 산다.",
  "updatedAt": "2026-12-11T12:50:00+09:00"
}
```

**데이터 설명**

| 필드 | 타입 | 설명 |
| --- | --- | --- |
| `personaId` | Number | 페르소나 ID |
| `status` | String | 현재 상태 |
| `name` | String | 페르소나 이름 |
| `userCallName` | String | 페르소나가 사용자를 부르는 호칭 |
| `relationshipDescription` | String | 저장된 관계 문자열. 콤마로 구분 |
| `personalityDescription` | String 또는 null | 저장된 성격 문자열. 콤마로 구분 |
| `speechStyle` | String 또는 null | 저장된 말투 문자열. 콤마로 구분 |
| `backgroundRules` | String 또는 null | 배경 설정 |
| `updatedAt` | String | 마지막 수정 시각. 한국 시간 오프셋을 포함한 ISO 8601 문자열 |

최종 편집 내용은 초안 수정 API로 먼저 저장합니다.

### Error Case

**Case 1 · `400 Bad Request` — 경로의 personaId가 숫자로 변환되지 않거나 Long 범위를 초과함**

```json
{
  "code": "INVALID_REQUEST",
  "message": "요청 내용을 확인해 주세요.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

**Case 2 · `401 Unauthorized` — 토큰이 없거나 유효하지 않음 또는 쓰기 시점에 회원이 비활성 상태임**

```json
{
  "code": "UNAUTHORIZED",
  "message": "유효한 Access Token이 필요합니다.",
  "date": "2026-12-11T12:30:00+09:00"
}
```

**Case 3 · `404 Not Found` — 초안이 없거나, 다른 회원 소유이거나, 삭제·만료되었거나, 상태가 DRAFT가 아님**

```json
{
  "code": "PERSONA_DRAFT_NOT_FOUND",
  "message": "이어 쓸 수 있는 초안을 찾을 수 없습니다.",
  "date": "2026-12-11T12:30:00+09:00"
}
```
