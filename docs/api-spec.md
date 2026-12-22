# MAJU API 명세 목록

API 목록과 요약이다. 요청·응답 상세는 `docs/api-spec-format.md` 양식으로 작성한다.

- 보호 API는 `Authorization: Bearer <accessToken>` 헤더가 필요하며, 인증 실패 시 `401`을 반환한다.
- 오류 본문은 공통 형식 `{ "code", "message", "date" }`(`common/api/ApiError`)를 사용한다.
- 날짜·시각은 `Asia/Seoul` 기준 ISO 8601로 표기한다.

## 회원 · 인증 (구현됨)

| 도메인 | HTTP 메서드 | 기능명 | API Path | 요청/응답 | 비고 |
|---|---|---|---|---|---|
| Auth | `POST` | 회원가입 | `/api/auth/signup` | JSON / `201` | |
| Auth | `POST` | 로그인 | `/api/auth/login` | JSON / `200` | 토큰 응답은 캐시하지 않음 |
| Auth | `POST` | 로그아웃 | `/api/auth/logout` | Bearer JWT / `204` | 현재 로그인 세션만 종료 |
| Member | `GET` | 내 정보 조회 | `/api/members/me` | Bearer JWT / `200`, `401`, `404` | |
| Member | `PATCH` | 내 정보 수정 | `/api/members/me` | JSON / `200`, `400`, `401`, `404` | 닉네임, 시간대 |
| Member | `DELETE` | 회원탈퇴 | `/api/members/me` | Bearer JWT / `204` | |
| Image | `POST` | 이미지 등록 | `/api/images` | multipart/form-data / `201` | 파일 파트 `file` |
| Image | `GET` | 이미지 조회 | `/api/images/{imageId}` | Bearer JWT / `200` | 본인 소유만. `image/png` 반환 |
| Image | `PUT` | 이미지 교체 | `/api/images/{imageId}` | multipart/form-data / `200` | 파일 파트 `file` |

## 페르소나

| 도메인 | HTTP 메서드 | 기능명 | API Path | 요청/응답 | 비고 |
|---|---|---|---|---|---|
| Persona | `GET` | 페르소나 선택지 조회 (카테고리·성격 태그) | `/api/persona-options` | Bearer JWT / `200`, `401` | 카테고리 목록 조회와 성격 태그 목록 조회를 하나로 합침 |
| Persona | `POST` | 페르소나 생성 | `/api/personas` | JSON / `201`, `400`, `401`, `422` | `DRAFT` 상태로 생성되고, 저장 완료 API로 `ACTIVE`가 된다. 성격 태그도 한 트랜잭션으로 함께 저장 |
| Persona | `POST` | 말투 미리보기 생성 | `/api/personas/{personaId}/preview` | JSON / `200`, `400`, `401`, `404`, `503` | AI로 샘플 응답만 만들고 DB에는 저장하지 않는다. 조회가 아닌 작업 실행이라 `POST` |
| Persona | `PATCH` | 페르소나 저장 완료 (상태 변경) | `/api/personas/{personaId}/status` | JSON / `200`, `400`, `401`, `404`, `409` | `DRAFT→ACTIVE`, `ACTIVE↔INACTIVE` 변경만 허용 |
| Persona | `GET` | 페르소나 목록 조회 (검색·필터) | `/api/personas` | Query / `200`, `400`, `401` | 검색·필터링을 Query Parameter로 함께 처리하며, 삭제된 페르소나는 제외 |
| Persona | `GET` | 페르소나 상세 조회 | `/api/personas/{personaId}` | Bearer JWT / `200`, `401`, `404` | 다른 회원의 페르소나는 존재를 숨기기 위해 `404` 반환 |
| Persona | `PATCH` | 페르소나 기본정보 수정 | `/api/personas/{personaId}` | JSON / `200`, `400`, `401`, `404`, `422` | 보낸 필드만 수정. 성격 태그·프로필 사진은 전용 `PUT` API 사용 |
| Persona | `PUT` | 성격 태그 변경 | `/api/personas/{personaId}/personality-tags` | JSON / `200`, `400`, `401`, `404` | 보낸 목록으로 통째로 교체. 남길 태그까지 전부 보내야 함 |
| Persona | `DELETE` | 페르소나 삭제 | `/api/personas/{personaId}` | Bearer JWT / `204`, `401`, `404` | 소프트 삭제(`deleted_at`). 기억·사진·금지 표현도 함께 삭제 처리 |

## 카톡 분석

| 도메인 | HTTP 메서드 | 기능명 | API Path | 요청/응답 | 비고 |
|---|---|---|---|---|---|
| Analysis | `POST` | 카카오톡 대화 업로드·분석 요청 | `/api/personas/{personaId}/analysisJobs` | multipart/form-data / `202`, `400`, `401`, `404`, `409`, `413`, `422` | 비동기 처리. 원본 파일은 분석 후 폐기 |
| Analysis | `GET` | 분석 결과 조회 | `/api/personas/{personaId}/analysisJobs/{jobId}` | Bearer JWT / `200`, `401`, `404` | 프론트는 `COMPLETED` 또는 `FAILED`가 될 때까지 2~3초마다 호출 |
| Analysis | `POST` | 분석 결과 반영 | `/api/personas/{personaId}/analysisJobs/{jobId}/apply` | JSON / `200`, `400`, `401`, `404`, `409` | 선택 내용은 `selected_result_json`에 저장하고, 기억은 `sourceType` `ANALYSIS`로 추가 |

## 기억

| 도메인 | HTTP 메서드 | 기능명 | API Path | 요청/응답 | 비고 |
|---|---|---|---|---|---|
| Memories | `POST` | 기억 글 작성 | `/api/personas/{personaId}/memories` | 미정 | |
| Memories | `GET` | 기억 목록 조회 | `/api/personas/{personaId}/memories` | 미정 | |
| Memories | `GET` | 기억 상세 조회 | `/api/personas/{personaId}/memories` | 미정 | |
| Memories | `PATCH` | 기억 수정 | `/api/personas/{personaId}/memories/{memoryId}` | 미정 | |
| Memories | `DELETE` | 기억 삭제 | `/api/personas/{personaId}/memories/{memoryId}` | 미정 | |
