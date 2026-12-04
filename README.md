# MAJU 백엔드

JDK 21, Gradle Wrapper, PostgreSQL 17을 사용합니다. 아래 명령은 Windows PowerShell 기준이며, 프로젝트 루트에서 실행합니다.

## 1. 애플리케이션 설정 파일 준비

```powershell
Copy-Item src/main/resources/application.properties.example src/main/resources/application.properties
```

설정 파일이 이미 있으면 복사 단계를 건너뜁니다. 애플리케이션은 기본 프로필에서 이 파일을 읽습니다. 실제 계정 정보와 JWT 서명 키는 Windows 환경 변수에 등록합니다. `application.properties.example`에는 환경 변수 참조만 들어 있고, 복사한 `application.properties`는 Git에서 제외됩니다.

| 환경 변수 | 필수 | 설명 |
| --- | --- | --- |
| `DB_URL` | 아니요 | 기본값은 `jdbc:postgresql://localhost:5432/maju`입니다. 호스트, 포트 또는 DB 이름이 다를 때 지정합니다. |
| `DB_USERNAME` | 예 | PostgreSQL 접속 계정입니다. 아래 로컬 예시는 `maju`를 사용합니다. |
| `DB_PASSWORD` | 예 | PostgreSQL 접속 비밀번호입니다. |
| `JWT_SECRET_BASE64` | 예 | 최소 32바이트의 무작위 키를 Base64로 인코딩한 값입니다. |

## 2. PostgreSQL 준비

Docker Desktop을 실행하고 아래 명령으로 컨테이너를 처음 한 번 생성합니다. 기존 컨테이너가 있다면 `docker start maju-postgres`로 시작하고, 처음 설정한 계정과 비밀번호를 사용합니다.

```powershell
$env:DB_USERNAME = 'maju'
$env:DB_PASSWORD = Read-Host '로컬 PostgreSQL 비밀번호' -MaskInput
$env:POSTGRES_PASSWORD = $env:DB_PASSWORD

docker run -d --name maju-postgres `
  -p 127.0.0.1:5432:5432 `
  -e POSTGRES_DB=maju `
  -e "POSTGRES_USER=$env:DB_USERNAME" `
  -e POSTGRES_PASSWORD `
  -e TZ=Asia/Seoul `
  -v maju-local-data:/var/lib/postgresql/data `
  postgres:17 -c timezone=Asia/Seoul

Remove-Item Env:POSTGRES_PASSWORD
```

회원가입과 로그인을 테스트하려면 `maju` DB에 `members` 테이블이 필요합니다. 새 DB에서 테이블이 아직 없다면 `docker exec -it maju-postgres psql -U maju -d maju`로 접속한 뒤 다음 SQL을 실행합니다. 애플리케이션은 실행 시 테이블을 자동 생성하지 않습니다.

```sql
CREATE TABLE public.members (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email VARCHAR(255) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    nickname VARCHAR(15) NOT NULL,
    profile_image_key VARCHAR(255),
    timezone VARCHAR(255) NOT NULL,
    role VARCHAR(255) NOT NULL DEFAULT 'USER',
    status VARCHAR(255) NOT NULL DEFAULT 'ACTIVE',
    deleted_at TIMESTAMPTZ(6),
    created_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_members_email UNIQUE (email),
    CONSTRAINT ck_members_nickname_length CHECK (char_length(nickname) BETWEEN 4 AND 15)
);
```

## 3. JWT 키 등록 및 실행

앞 단계에서 지정한 DB 계정과 비밀번호를 같은 PowerShell 창에서 Windows 사용자 환경 변수로 등록합니다. 이미 JWT 키를 등록했다면 기존 값을 사용합니다.

```powershell
[Environment]::SetEnvironmentVariable('DB_USERNAME', $env:DB_USERNAME, 'User')
[Environment]::SetEnvironmentVariable('DB_PASSWORD', $env:DB_PASSWORD, 'User')

if (-not [Environment]::GetEnvironmentVariable('JWT_SECRET_BASE64', 'User')) {
    $key = [byte[]]::new(32)
    $rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($key)
    $rng.Dispose()
    [Environment]::SetEnvironmentVariable('JWT_SECRET_BASE64', [Convert]::ToBase64String($key), 'User')
}
```

기존 컨테이너를 재사용했다면 등록 명령을 실행하기 전에 `DB_USERNAME`과 `DB_PASSWORD`에 기존 계정 정보를 입력합니다. 환경 변수 등록 후 IntelliJ를 완전히 종료하고 다시 연 뒤 `MajuBackApplication`을 실행합니다. 기본 주소는 `http://localhost:8080`입니다.

일반 테스트는 H2를 사용하며 `.\gradlew.bat test`로 실행할 수 있습니다.
