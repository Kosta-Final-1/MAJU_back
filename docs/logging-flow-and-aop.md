# MAJU 로그 관리 흐름과 AOP 구조

[공통 코드](../src/main/java/web/mvc/maju_back/common/logging/)

**요청 한 건은 `access.log`에서 찾고, 같은 `traceId`로 서비스와 백그라운드 작업을 따라간다.** 팀원이 작성한 `log.info()`는 호출 시점에 SLF4J를 통해 Logback으로 전달된다. AOP는 서비스 실행 시간을 측정하고 필요한 로그를 추가한다.

## 1. API 요청 한 건 따라가기

예를 들어 10번 회원이 `POST /api/chat-rooms/25/messages`를 호출하면 다음 순서로 처리된다. 그림은 인증에 성공하고 MVC가 응답 본문을 반환하는 경우다.

```mermaid
sequenceDiagram
    participant F as RequestLoggingFilter
    participant S as Security / MemberLoggingFilter
    participant C as Controller
    participant P as 서비스 프록시 / AOP
    participant B as 실제 서비스
    participant R as ResponseLoggingAdvice
    participant L as Logback
    F->>F: 시간 측정 시작, LoggingContext 생성
    F->>S: chain.doFilter()
    S->>S: JWT 인증 후 memberId 등록
    S->>C: 요청 전달
    C->>P: 서비스 호출
    P->>B: 시간 측정 시작 후 proceed()
    B->>L: 업무 로그가 있으면 즉시 기록
    B-->>P: 결과 반환
    P->>P: 전체 시간과 자체 시간 계산
    opt 지연 기준 이상 또는 DEBUG 활성화
        P->>L: 성능 로그 기록
    end
    P-->>C: 결과 반환
    C-->>R: MVC가 응답 본문 전달
    R->>R: 해당하는 오류 코드 또는 작업 ID 수집
    R-->>F: 응답 처리 후 필터 체인 복귀
    F->>L: ACCESS 요청 요약 한 건 기록
    F->>F: LoggingContext.close()로 MDC 복원
```

### 코드에서 먼저 볼 지점

1. [RequestLoggingFilter.doFilterInternal](../src/main/java/web/mvc/maju_back/common/logging/filter/RequestLoggingFilter.java)은 `/api/` 요청을 감싼다. `chain.doFilter()` 앞에서 측정을 시작하고, 정상 반환과 예외 전파 모두 `finally`에서 요청을 요약한다.
2. [LoggingContext](../src/main/java/web/mvc/maju_back/common/logging/support/LoggingContext.java)는 현재 스레드의 로그 정보인 MDC를 보관하고 새 `traceId`와 `memberId=anonymous`를 설정한다. 종료 시 이전 상태를 복원하거나 비워 다음 요청에 정보가 섞이지 않게 한다.
3. [MemberLoggingFilter](../src/main/java/web/mvc/maju_back/common/logging/filter/MemberLoggingFilter.java)는 JWT 인증 후 회원 ID를 설정한다. 로그인 요청은 인증 전부터 시작하므로 [AuthService](../src/main/java/web/mvc/maju_back/common/logging/../../auth/service/AuthService.java)가 로그인 성공 시 직접 `identify()`를 호출한다.
4. [ResponseLoggingAdvice](../src/main/java/web/mvc/maju_back/common/logging/advice/ResponseLoggingAdvice.java)는 응답을 그대로 반환하면서 `ApiError.code` 또는 `AnalysisJobResponse.jobId`를 요청 속성에 담는다. 이 MVC Advice와 서비스 실행을 감싸는 AOP의 `@Around`는 각각 다른 시점에 동작한다.
5. [RequestLogExtractor](../src/main/java/web/mvc/maju_back/common/logging/support/RequestLogExtractor.java)는 등록된 경로 패턴과 허용된 숫자 식별자를 추출한다. 경로를 확인할 수 없으면 `UNMATCHED`를 기록한다. `roomId` 같은 경로 변수는 요청 요약에 붙으며 모든 서비스 로그에 자동으로 복사되지는 않는다.

요청 요약 예시에서 추적 ID는 읽기 쉽게 줄였다.

```text
[INFO] [ACCESS] traceId=abc-123 | memberId=10 | roomId=25
    POST /api/chat-rooms/{roomId}/messages | 201 CREATED
    duration=1250ms | 2026-12-22 10:30:15.123
```

## 2. 어떤 메서드에 AOP가 적용되는가

[ExecutionLoggingAspect](../src/main/java/web/mvc/maju_back/common/logging/aspect/ExecutionLoggingAspect.java)의 핵심 선언은 다음과 같다.

```java
@Pointcut("execution(public * web.mvc.maju_back..*(..))"
        + " && @within(org.springframework.stereotype.Service)"
        + " && !within(web.mvc.maju_back.common.logging..*)")
private void serviceLayer() {}

@Pointcut("execution(public * web.mvc.maju_back..ai.SpringAi*.*(..))"
        + " || execution(public * web.mvc.maju_back.chat.client.EmbeddingClient.*(..))")
private void externalClient() {}

@Around("serviceLayer() || externalClient()")
public Object measure(ProceedingJoinPoint joinPoint) throws Throwable {
    // 실제 측정 코드는 아래 흐름 참고
    return joinPoint.proceed();
}
```

`serviceLayer()`와 `externalClient()`는 조건에 이름을 붙이는 빈 메서드다. Spring이 Bean에 적용할 조건을 판단해 프록시를 만들고, 호출이 프록시를 통과할 때 `@Around`의 코드를 실행한다. 위 예시의 `measure()` 본문은 호출 관계만 보여준다.

| 표현식 | 프로젝트에서 선택하는 대상 |
|---|---|
| `execution(public * web.mvc.maju_back..*(..))` | 프로젝트 하위 패키지의 public 메서드. 반환 타입과 인자 제한 없음 |
| `@within(...Service)` | 클래스에 Spring의 `@Service`가 선언된 경우 |
| `!within(...common.logging..*)` | 공통 로그 패키지 제외 |
| `&&` / `\|\|` | 모든 조건 충족 / 한 조건 이상 충족 |
| `@annotation(...Scheduled)` | 메서드에 `@Scheduled`가 선언된 경우. 작업 AOP에서 사용 |
| `args(jobId,..)` | 분석 Worker의 첫 번째 인자를 Advice의 `jobId`에 연결 |

### 서비스 구조가 달라도 같은 규칙을 적용하는 방법

```mermaid
flowchart LR
    C[호출자] -->|PersonaService 인터페이스| P1[프록시 A]
    P1 --> A[PersonaServiceImpl]
    C -->|ChatReplyService 클래스| P2[프록시 B]
    P2 --> B[ChatReplyService]
    B -->|같은 객체 안에서 직접 호출| F[fill]
```

- **인터페이스와 구현체** — `PersonaServiceImpl`에 `@Service`가 있으면 인터페이스를 통해 주입받아 호출해도 측정된다.
- **단일 클래스와 세분화된 서비스** — `ChatReplyService`처럼 클래스 이름에 관계없이 조건을 충족하는 Bean마다 적용된다. 다른 서비스의 프록시를 호출하면 해당 호출도 따로 측정된다.
- **자기 호출** — 같은 객체에서 직접 호출하는 메서드는 프록시를 거치지 않는다. 예를 들어 `reply()` 안의 `fill()` 시간은 바깥 호출에 포함된다. private 메서드도 이 Pointcut의 대상에서 제외된다.
- **외부 연동** — `ai` 패키지의 `SpringAi*` 클래스와 `EmbeddingClient`는 별도 조건으로 포함한다. 새 클라이언트가 조건에 맞지 않으면 Pointcut을 검토한다.

### 실행 시간과 중복 경고

`measure()`는 시작 시간을 저장하고 `joinPoint.proceed()`로 다음 처리 단계에 제어를 넘긴다. 반환 또는 예외 발생 후 `finally`에서 시간을 정산한다. 원래 반환값과 예외는 호출자에게 그대로 전달한다.

| 항목 | 의미 | 예시 |
|---|---|---|
| ACCESS의 `duration` | 필터가 관찰한 요청 전체 처리 시간 | 1,250ms |
| SERVICE의 `duration` | 해당 메서드에 포함된 하위 호출까지 합친 시간 | 1,200ms |
| SERVICE의 `selfDuration` | 전체 시간에서 같은 스레드의 직접 하위 AOP 측정 시간을 뺀 값 | 1,200 − 950 = 250ms |

예를 들어 일반 서비스 안에서 측정된 하위 호출이 950ms라면 부모의 자체 시간은 250ms다. 일반 기준 1초보다 짧아 부모에는 지연 경고가 남지 않는다. 하위 호출은 자체 기준으로 판정한다. 프록시를 거치지 않은 DB 대기 등은 자체 시간에 포함될 수 있다.

[LoggingProperties](../src/main/java/web/mvc/maju_back/common/logging/config/LoggingProperties.java)의 기본값은 일반 1초, 인증 2초, AI 10초, 카카오 분석 클라이언트 30초, 임베딩 3초다. `selfDuration`이 기준 이상이면 WARN, 미만이면 DEBUG가 활성화된 경우에만 기록한다.

## 3. 로그가 파일로 저장되는 경로

```mermaid
flowchart TD
    A[업무 로그와 AOP 로그] --> S[SLF4J]
    B[필터의 요청 요약] --> S
    S --> L[Logback]
    M[MDC 추적 정보] -.-> L
    X[logback-spring.xml] -.-> L
    L -->|ACCESS 전용 로거| C[access.log]
    L -->|일반 로그| D[application.log]
    L -->|일반 ERROR 추가 저장| E[error.log]
    L --> F[서버 콘솔]
```

서비스에서는 `@Slf4j`와 `log.info("답장 저장 완료 roomId={}", roomId)`처럼 일반 SLF4J 호출을 사용한다. [Logback 설정](../src/main/resources/logback-spring.xml)이 출력 형식과 파일 분리, 압축, 보관을 담당한다. 기본 레벨은 INFO이며 `MAJU_LOG_LEVEL=DEBUG`로 애플리케이션 DEBUG 로그를 활성화할 수 있다. 메시지에 토큰, 대화 원문, 요청 본문을 직접 넣지 않는다.

### 오류가 발생하면 어디에서 찾는가

| 상황 | 수집 경로 | 확인할 파일 |
|---|---|---|
| 일반 응답 및 401·403을 제외한 4xx | 필터가 INFO로 요청 요약. MVC 오류는 응답 Advice에서 코드 수집 | `access/access.log` |
| 401, 403 | 필터가 WARN으로 요청 요약. MVC 이전 인증 실패는 [ApiAuthenticationEntryPoint](../src/main/java/web/mvc/maju_back/common/logging/../../security/ApiAuthenticationEntryPoint.java)에서 코드 전달 | `access/access.log` |
| 5xx | 필터가 ACCESS와 일반 ERROR를 각각 기록 | 위 파일과 `application/application.log`, `error/error.log` |
| 서비스에서 직접 호출한 `log.error()` | HTTP 상태와 독립적으로 일반 ERROR 기록 | `application/application.log`, `error/error.log` |

미처리 예외가 필터까지 전파되고 응답이 아직 확정되지 않았으며 상태가 400 미만이면 로그에 500으로 기록한다. 필터는 예외를 다시 던진다. 도메인 오류 코드가 없으면 HTTP 상태 이름 등을 사용한다.

## 4. 카카오톡 분석과 백그라운드 작업

```mermaid
sequenceDiagram
    participant H as HTTP 요청 스레드
    participant D as MdcTaskDecorator
    participant A as TaskLoggingAspect
    participant W as KakaoAnalysisWorker
    H->>D: 분석 작업 제출 시 traceId와 memberId 복사
    par 접수 응답
        H->>H: 응답의 jobId 수집 후 ACCESS 기록
        H->>H: 요청 MDC 복원
    and 분석 실행
        D->>A: 작업 스레드에 추적 정보와 ANALYSIS 유형 설정
        A->>W: jobId 연결 후 run 실행
        W->>W: 분석 및 상태 저장, 완료 또는 실패 기록
        W-->>A: 작업 반환
        A->>A: 작업 시간 기록 및 jobId 정리
        A-->>D: 작업 스레드 MDC 복원
    end
```

- [MdcTaskDecorator](../src/main/java/web/mvc/maju_back/common/logging/support/MdcTaskDecorator.java)가 요청 정보를 작업 스레드로 전달한다. 접수 응답과 분석 종료 순서는 달라질 수 있다. 최초 요청과 작업은 `traceId`, 별도 상태 조회 요청은 `jobId`로 연결한다.
- [TaskLoggingAspect](../src/main/java/web/mvc/maju_back/common/logging/aspect/TaskLoggingAspect.java)는 `KakaoAnalysisWorker.run(..)`을 직접 지정한다. Worker가 분석 실패를 처리하고 정상 반환할 수도 있으므로 **작업 종료 로그만으로 분석 성공을 판단하지 않는다.** 같은 `jobId`의 완료·실패 로그와 저장 상태를 확인한다.
- `@Scheduled` 메서드와 `KakaoAnalysisRecovery.failUnfinishedJobs()`는 새 추적 ID를 발급하고 회원 정보 없이 `SCHEDULER` 유형으로 측정한다.
- Python 임베딩 서버는 Java [EmbeddingClient](../src/main/java/web/mvc/maju_back/common/logging/../../chat/client/EmbeddingClient.java)의 `requestId`로 연결한다. Python 쪽 기록은 해당 컨테이너 콘솔에서 찾는다.

## 5. 장애를 추적하는 순서

1. `access.log`에서 시간대, 회원 ID, 대상 ID로 요청을 찾고 경로, HTTP 상태, 오류 코드를 확인한다.
2. 같은 `traceId`로 `application.log`와 `error.log`를 검색한다. HTTP 성공 응답이라도 서비스 내부에서 처리한 실패가 WARN으로 남을 수 있다.
3. 응답이 늦었다면 `SLOW_EXECUTION`과 `selfDuration`을 확인한다. 정상 범위의 개별 호출은 기본 INFO 설정에서 생략된다.
4. 비동기 분석은 `jobId`, Python 임베딩 호출은 `requestId`로 이어서 확인한다.

## 접속 IP 확인

파일 access.log의 clientIp는 ALB에 연결한 클라이언트 주소다. 콘솔에는 출력하지 않는다.
배포 시 ALB의 X-Forwarded-For 처리 모드는 append로 유지하고 BE 8080 인바운드는 ALB 보안 그룹에서만 허용한다.
CD의 MAJU_LOG_PROXY_CIDRS는 사설 IPv4 대역으로 설정되어 있으므로 실제 ALB 서브넷 CIDR 목록으로 좁히는 것을 권장한다.
목록 밖의 연결이나 헤더 누락·형식 오류 시 직접 연결 주소를 기록한다. 로컬 기본값은 빈 목록이다.

## ALB 상태 검사

GET /api/health는 인증 없이 빈 200 응답을 반환한다. 애플리케이션의 HTTP 응답 여부만 확인하고 DB나 Redis 연결은 검사하지 않는다.
쿼리 없는 이 요청이 MAJU_LOG_PROXY_CIDRS에 포함된 주소에서 오고 User-Agent가 ELB-HealthChecker/2.0이며 X-Forwarded-For가 없을 때만 예외 없는 200 응답을 ACCESS 로그에서 생략한다. 일반 요청과 실패 응답은 계속 기록한다.

1. BE 배포 후 서버에서 curl -i http://localhost:8080/api/health 로 200을 확인한다.
2. BE 대상 그룹의 기존 상태 검사 설정을 기록하고 경로를 /api/health, 성공 코드를 200으로 변경한다.
3. 대상이 Healthy인지 확인하고 access.log에서 주기적인 요청이 사라지는지 확인한다.
4. 전용 경로가 없는 버전으로 롤백할 때는 대상 그룹의 기존 설정을 먼저 복원한다.

CD에서 배포 및 롤백 시 수행하는 /api/personas 인증 검사는 별도로 유지한다.

## 브라우저별 접근 기록

access.log에서 memberId는 인증된 회원, visitorId는 같은 브라우저 쿠키를 보낸 요청을 구분한다.
device, os, browser는 User-Agent에서 추정한 분류이며 식별할 수 없는 값은 Unknown이다. 원본 User-Agent는 저장하지 않는다.

- 일반 API 첫 요청에서 무작위 UUID v4를 maju_visitor 쿠키로 발급한다. 발급 시점부터 30일간 유지하며 만료를 연장하지 않는다.
- 쿠키는 해당 호스트의 /api 경로에서 Secure, HttpOnly, SameSite=Lax로 동작한다. HTTPS 환경에서 확인한다.
- /api/health 및 OPTIONS 요청은 쿠키를 발급하거나 읽지 않으며, 기록되는 경우 visitorId는 -이다.
- 쿠키 삭제, 차단, 시크릿 창, 다른 브라우저에서는 ID가 달라질 수 있다. 공유 브라우저에서는 다른 회원도 같은 ID를 쓸 수 있다.
- 쿠키와 User-Agent는 클라이언트가 바꿀 수 있다. 인증, 권한 판단, 개인 신원 확인에는 사용하지 않는다.
