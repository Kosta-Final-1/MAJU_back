# MAJU 백엔드

JDK 21, Gradle Wrapper, PostgreSQL 17을 사용합니다.   
환경변수 값은 application.properties.example문서를 확인해주신 다음에 apiod(오태호)에게 문의를 해주세요.
## 로그인 세션 테이블

회원 테이블(`public.members`)을 준비한 뒤 [로그인 세션 테이블 SQL](docs/sql/create_login_sessions.sql)을 PostgreSQL의 `maju` DB에 한 번 적용합니다. 기존 DB에도 이 테이블이 필요합니다.

```powershell
Get-Content docs/sql/create_login_sessions.sql | docker exec -i maju-postgres psql -U maju -d maju -v ON_ERROR_STOP=1
```

세션 ID가 포함되기 전에 발급된 Access Token을 사용하는 클라이언트는 다시 로그인해야 합니다.
