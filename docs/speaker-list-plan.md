# 화자 목록 조회 API 구현 계획

카카오톡 내보내기 txt를 받아 화자 이름과 메시지 수를 돌려준다. 파일은 저장하지 않는다. 여기서 만드는 인코딩 검사와 파서는 업로드·분석 API에서 그대로 다시 쓴다. 전체 설계는 [kakaotalk.md](kakaotalk.md)를 따른다.

## API

`POST /api/personas/{personaId}/analysis-jobs/speakers` (multipart/form-data, Bearer JWT)

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| `file` | 파일 | 예 | 카카오톡 내보내기 `.txt`, 최대 10MB |

```json
{
  "speakers": [
    { "name": "짱구", "messageCount": 52, "suggested": true },
    { "name": "남경은", "messageCount": 31, "suggested": false }
  ]
}
```

| 상태 | 코드 | 조건 |
|---|---|---|
| 400 | `INVALID_REQUEST` | `file`이 없거나 비어 있음, `personaId`가 숫자가 아님 |
| 401 | `UNAUTHORIZED` | 토큰 없음·만료 |
| 404 | `PERSONA_NOT_FOUND` | 없는 페르소나, 다른 회원의 페르소나, 삭제된 페르소나 |
| 413 | `FILE_TOO_LARGE` | 파일이 10MB를 넘음 |
| 422 | `INVALID_FILE_ENCODING` | UTF-8로 읽을 수 없음 |
| 422 | `NO_MESSAGES` | 메시지를 하나도 찾지 못함 |

- 400은 가이드의 오류 목록에 없지만 파일 누락을 422로 볼 수는 없어 추가한다. `api-spec.md`에도 반영한다.
- 검사 순서는 **페르소나 소유 확인 → 크기 → 인코딩 → 파싱**이다. 남의 페르소나에 잘못된 파일을 보내도 404가 먼저 나와 존재 여부가 드러나지 않는다.
- 정렬은 메시지 수가 많은 순, 같으면 이름순이다.

## 파일 구성

모두 `web.mvc.maju_back.persona.analysis` 아래에 둔다.

| 패키지 | 클래스 | 역할 |
|---|---|---|
| `parser` | `KakaoTextDecoder` | 바이트를 UTF-8로 엄격하게 디코딩하고 맨 앞 BOM을 지운다 |
| `parser` | `KakaoTxtParser` | 텍스트를 `KakaoMessage` 목록으로 바꾼다 |
| `parser` | `KakaoMessage` (record) | `speaker`, `sentAt`, `content` |
| `service` | `KakaoSpeakerService` | 소유 확인, 디코딩, 파싱, 화자별 집계 |
| `controller` | `KakaoAnalysisController` | `/api/personas/{personaId}/analysis-jobs` 아래 엔드포인트. 업로드·조회·반영 API도 여기에 추가한다 |
| `controller` | `KakaoAnalysisExceptionHandler` | 이 컨트롤러로 범위를 제한한 오류 변환 |
| `dto` | `SpeakerListResponse`, `SpeakerResponse` | 응답 |
| `exception` | `KakaoAnalysisErrorCode` | 위 오류 코드와 HTTP 상태, 메시지 |
| `exception` | `InvalidFileEncodingException`, `NoMessagesException`, `KakaoFileTooLargeException` | 도메인 예외 |

`parser`의 클래스는 Spring에 기대지 않는 일반 클래스로 만든다. `MultipartFile` 대신 `byte[]`와 `String`을 받는다.

## 구현 단계

### 1. 업로드 용량 설정

- `ImageUploadConfig`의 `multipartConfigElement()`를 파일 10MB, 요청 11MB로 올린다. `MAX_IMAGE_SIZE`(5MB)는 `ImageContent`가 이미지 검사에 쓰므로 그대로 둔다.
- 10MB를 넘는 파일은 컨트롤러에 오기 전에 `MaxUploadSizeExceededException`이 나서 전역 `ImageExceptionHandler`가 받는다. 이 처리기의 메시지를 "파일 크기가 허용 범위를 넘었습니다." 같은 공통 문장으로 바꾼다. 코드 `FILE_TOO_LARGE`와 413은 그대로라 기존 테스트에 영향이 없다.
- 확인: 기존 이미지 업로드 테스트(5MB 경계, 초과 413)가 그대로 통과한다.

### 2. 목업 파일 준비

- 팀원의 실제 대화방을 Android, iOS, PC에서 하나씩 내보내 머리글·날짜·시각·시스템 문구의 모양을 확인한다. 내용은 직접 쓴 문장으로 바꾼다.
- `src/test/resources/kakao/`에 `mobile_basic.txt`, `pc_basic.txt`, `multiline_and_system.txt`, `with_bom.txt`, `euc_kr.txt`를 만든다. `group_chat.txt`, `sensitive.txt`, `jjanggu_full.txt`는 업로드 API 때 만든다.

### 3. `KakaoTextDecoder`

- `StandardCharsets.UTF_8.newDecoder()`에 `CodingErrorAction.REPORT`를 걸어 디코딩한다. 기본 `new String(bytes, UTF_8)`은 깨진 바이트를 `�`로 바꿔 버려 오류를 잡지 못한다.
- 맨 앞 `﻿`를 지운다.
- 실패하면 `InvalidFileEncodingException`.
- 테스트: 정상 UTF-8, BOM 있는 파일, EUC-KR 파일(예외).

### 4. `KakaoTxtParser`

줄 단위로 읽고 각 줄을 아래 순서로 판별한다. 정규식은 2단계에서 확인한 실제 모양에 맞춰 확정한다.

| 줄 종류 | 예시 (확인 전) | 처리 |
|---|---|---|
| 모바일 메시지 | `2026. 7. 14. 오후 3:12, 짱구 : 내용` | 새 메시지 |
| PC 메시지 | `[짱구] [오후 3:12] 내용` | 새 메시지. 날짜는 직전 날짜 구분선에서 가져온다 |
| PC 날짜 구분선 | `--------------- 2026년 7월 14일 화요일 ---------------` | 현재 날짜만 바꾼다 |
| 모바일 날짜 줄 | `2026년 7월 14일 화요일` | 버린다 |
| 입장·퇴장 | `짱구님이 들어왔습니다.`, `... 짱구님이 나갔습니다.` | 버린다. 앞 메시지에 붙이지 않는다 |
| 첫 메시지 앞의 줄 | 채팅방 이름, 저장한 날짜, 안내 문구 | 버린다 |
| 그 밖의 줄 | 여러 줄 메시지의 다음 줄 | 앞 메시지 내용에 줄바꿈과 함께 붙인다 |

- 내용이 `사진`, `이모티콘`, `삭제된 메시지입니다.`뿐인 메시지는 결과에서 뺀다. `사진 2장`, `동영상`, `파일:` 같은 변형이 있는지 2단계에서 확인하고 목록에 더한다.
- `오전 12:05`는 0시, `오후 12:05`는 12시로 바꾼다.
- 화자 이름은 앞뒤 공백만 지우고 그대로 둔다. 업로드 때 `speakerName`과 글자까지 비교하기 때문이다.
- 테스트: 모바일·PC 각각 메시지 수와 화자, 여러 줄 메시지, 입장·퇴장 줄 제외, "이모티콘" 등 제외, 머리글 제외, 오전·오후 12시 변환.

### 5. `KakaoSpeakerService`

```text
listSpeakers(memberId, personaId, MultipartFile file)
  1. personaRepository.findByIdAndMemberIdAndDeletedAtIsNull(personaId, memberId)
       없으면 PersonaNotFoundException
  2. file.getSize() > 10MB 이면 KakaoFileTooLargeException
  3. KakaoTextDecoder.decode(file.getBytes())
  4. KakaoTalkParser.parse(text), 비어 있으면 NoMessagesException
  5. 화자별로 세고, persona.getPersonaInfo().getName()과 같은 화자에 suggested = true
```

- `@Transactional(readOnly = true)`로 둔다. 파일 처리는 짧고 DB 작업이 조회 한 번뿐이라 트랜잭션을 나누지 않는다.
- 2번은 컨테이너 제한(1단계)과 같은 값이지만, 서비스에서도 한 번 더 확인해 이 API 고유의 메시지를 준다.
- 파일 내용과 메시지 원문은 로그에 남기지 않는다.
- 테스트(Mockito): 소유하지 않은 페르소나 404, 메시지 없음 422, `suggested` 표시, 정렬 순서.

### 6. 컨트롤러와 오류 처리

```java
@PostMapping(value = "/speakers", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
public ResponseEntity<SpeakerListResponse> listSpeakers(
        @AuthenticationPrincipal Jwt jwt,
        @PathVariable("personaId") Long personaId,
        @RequestPart("file") MultipartFile file)
```

- `KakaoAnalysisExceptionHandler`는 `@RestControllerAdvice(assignableTypes = KakaoAnalysisController.class)`와 `Ordered.HIGHEST_PRECEDENCE`로 둔다. `PersonaExceptionHandler`와 같은 방식이다.
- 처리할 예외: `MissingServletRequestPartException`·`MethodArgumentTypeMismatchException`(400), `PersonaNotFoundException`(404), `KakaoFileTooLargeException`(413), `InvalidFileEncodingException`·`NoMessagesException`(422).
- 테스트(`@SpringBootTest` + MockMvc, 기존 `PersonaReadApiTest`와 같은 H2 설정): 200 응답 구조, 토큰 없음 401, 남의 페르소나 404, 파일 없음 400, 10MB 초과 413, EUC-KR 422, 메시지 없음 422.

### 7. 문서

- `api-spec.md`: 경로를 `analysis-jobs`로 바꾸고 화자 목록 API를 추가한다.
- `docs/bruno/MAJU`에 요청 예시를 추가한다.

## 결정할 것

- **DRAFT 페르소나 허용 여부:** 카카오톡 분석이 페르소나를 만드는 중에 쓰인다면 DRAFT도 받아야 한다. 이 계획은 DRAFT를 허용하는 `findByIdAndMemberIdAndDeletedAtIsNull`을 쓴다. 완성된 페르소나만 받으려면 `findByIdAndMemberIdAndStatusNotAndDeletedAtIsNull`로 바꾼다.
- **`NO_MESSAGES` 기준:** 화자가 1명뿐인 파일(혼자 쓴 메모 대화방)도 200으로 돌려줄지. 이 계획은 메시지가 하나라도 있으면 200이다.
