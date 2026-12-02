# MAJU 백엔드 코드 컨벤션

Java 21, Spring Boot, Maven 기준의 팀 합의용 초안이다. `MAJU_back`에서는 `docs/be-code-convention.md`에 둔다.

## 명명과 포맷

| 대상 | 규칙 | 예시 |
| --- | --- | --- |
| 클래스, 인터페이스, record | PascalCase | `ProjectService`, `ProjectCreateRequest` |
| 메서드와 변수 | camelCase | `findProject`, `projectId` |
| 상수와 enum 값 | UPPER_SNAKE_CASE | `DEFAULT_PAGE_SIZE`, `PROJECT_NOT_FOUND` |
| 새 패키지 세그먼트 | 소문자 | `project`, `controller` |

- 공백 4칸으로 들여쓰고, 여는 중괄호는 선언과 같은 줄에 둔다. 한 줄은 120자 안팎을 기준으로 줄바꿈한다. 제어문에는 중괄호를 사용한다.
- 명시적 import를 사용하고 static import는 별도 그룹으로 둔다. 클래스는 상수 → 필드 → 생성자 → 공개 메서드 → 내부 메서드 순으로 배치한다.
- 생성자로 주입하는 필드는 `private final`로 선언한다. 이미 선언된 Lombok의 `@RequiredArgsConstructor`를 사용할 수 있다. 메서드 인자와 지역 변수에 `final`을 일괄 적용할 필요는 없다.

## 패키지와 계층

기존 베이스 패키지 `web.mvc.maju_back` 아래에 도메인별 패키지를 둔다. 기능을 추가할 때 필요한 하위 패키지를 만든다.

```text
web.mvc.maju_back
  project/
    controller/
    service/
    repository/
    domain/
    dto/
```

- **Controller**는 `@RestController`에서 요청을 받고 `@Valid`로 입력을 검증한 뒤 서비스에 위임한다. 응답 상태와 본문은 `ResponseEntity`로 명시하며, JPA 엔티티는 API에 직접 노출하지 않는다.
- **DTO**는 요청·응답 역할을 이름에 드러내고 단순 전달 객체에는 `record`를 사용한다. 단일 객체의 변환은 `from`, 여러 값으로 만들 때는 `of`를 사용한다. 필수 값 및 형식 검증은 요청 DTO에 둔다.
- **Service**는 유스케이스와 트랜잭션 경계를 담당한다. JPA를 사용하는 서비스의 조회는 `@Transactional(readOnly = true)`, 생성·수정·삭제는 `@Transactional`로 선언한다. 클래스에 조회 기본값을 두면 변경 메서드에서 재정의한다.
- **Domain**은 상태 변경을 의미 있는 메서드로 표현하고 불변식을 검증한다. DB에 필요한 `nullable`, 유일성, 외래 키 등의 제약을 스키마 변경과 함께 검토한다.
- **Repository**는 기본 CRUD에 `JpaRepository`를 사용한다. 복잡한 조회에서 기존 QueryDSL을 사용할 수 있다. 조회 쿼리 변경 시 페이징, 정렬, N+1 가능성을 확인한다.
- **오류 응답**은 `@RestControllerAdvice`에서 일관되게 변환한다. 도메인 오류는 `PROJECT_NOT_FOUND`처럼 안정적인 코드와 대응 HTTP 상태를 정의한다. 내부 예외 상세와 민감정보는 응답에 포함하지 않는다.

## `.properties` 환경 설정

- 개인 개발 값은 `src/main/resources/application-local.properties`에 넣고 `local` 프로필로 실행한다. 신규 팀원용 키 목록과 공개 가능한 값은 `src/main/resources/application-local.properties.example`에 둔다. 개발·운영 값은 실행 환경에서 환경 변수나 외부 `.properties` 파일로 공급한다.
- Git에는 공개 가능한 공통 기본값과 `${DB_PASSWORD}` 같은 참조를 포함한 `application.properties`를 둘 수 있다. 실제 접속 정보와 비밀값이 있는 로컬·배포 설정 파일은 커밋에서 제외한다.
- 적용 시 기존 `.gitignore`의 `*.properties`를 아래와 같이 좁힌다. `application-local.properties.example`은 이 패턴에 해당하지 않으며, `.mvn/wrapper/maven-wrapper.properties`는 `mvnw` 및 `mvnw.cmd`와 함께 추적한다.

```gitignore
/src/main/resources/application-*.properties
/config/application*.properties
```

```properties
spring.datasource.url=${DB_URL}
spring.datasource.username=${DB_USERNAME}
spring.datasource.password=${DB_PASSWORD}
```

Windows에서는 `./mvnw.cmd spring-boot:run "-Dspring-boot.run.profiles=local"`로 실행한다. Maven Wrapper 설정 파일을 먼저 복원하고, 구동에 필요한 DB 값을 준비한다.

## 테스트와 CodeRabbit

- Java 21로 `./mvnw verify`를 실행한다. Windows에서는 `./mvnw.cmd verify`를 사용한다. 동일 명령으로 CI를 구성하며 테스트 설정에는 개발자 개인 DB에 의존하지 않는 테스트 전용 값을 사용한다.
- 핵심 규칙은 JUnit으로 성공과 실패를 검증한다. 컨트롤러 테스트는 상태 코드, 응답 계약, 잘못된 입력을 확인한다. 실제 DB 동작에 의존하는 쿼리는 MySQL 호환 환경에서 검증한다. 기존 테스트 의존성을 우선 사용하고, 입력 검증 구현 시 `spring-boot-starter-validation`을 추가한다. 자동 포맷 검사가 필요해지면 Spotless 등 Maven 플러그인 도입을 검토한다.
- CodeRabbit을 GitHub 저장소에 연결한 뒤 루트 `.coderabbit.yaml`에 아래 예시를 적용한다. PR 작성자는 API·DB 변경과 검증 결과를 명시하고, 팀 리뷰어가 동작과 자동 리뷰 지적을 확인한다.

```yaml
version: 2
language: ko-KR
reviews:
  auto_review:
    enabled: true
  path_instructions:
    - path: 'src/main/java/**/*.java'
      instructions: |
        docs/be-code-convention.md를 기준으로 리뷰한다.
        요청 검증, 트랜잭션 경계, 엔티티 노출, 예외 응답, N+1 가능성을 확인한다.
    - path: '**/*'
      instructions: |
        비밀값 커밋과 개발자 개인 환경에 의존하는 설정을 확인한다.
```

[모아온 BE 컨벤션](https://github.com/woowacourse-teams/2025-moaon/blob/develop/docs/be-code-convention.md) · [Spring Boot 외부 설정 문서](https://docs.spring.io/spring-boot/reference/features/external-config.html) · [CodeRabbit 설정 문서](https://docs.coderabbit.ai/reference/configuration)
