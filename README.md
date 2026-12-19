# MAJU 백엔드

JDK 21, Gradle Wrapper, PostgreSQL 17, Redis 7을 사용합니다.

환경변수 값은 application.properties.example문서를 확인해주신 다음에 apiod(오태호)에게 문의를 해주세요.

## 회원 재가입 및 비밀번호 변경 배포

1. 기존 PostgreSQL DB에 [재가입 마이그레이션](docs/sql/migration/allow_signup_after_member_withdrawal.sql)을 적용합니다.
2. 구버전 인스턴스로 새 로그인 요청이 들어가지 않도록 라우팅을 전환하고, 이미 처리 중인 구버전 로그인 요청이 모두 끝났는지 확인합니다.
3. 이후 신버전에서 비밀번호 변경 요청을 받습니다. 구버전 로그인 인스턴스로 트래픽을 되돌릴 때도 먼저 비밀번호 변경 요청 유입을 중단하고 진행 중인 변경 요청을 종료합니다.

### 롤백

- 애플리케이션만 롤백할 때는 활성 회원 대상 부분 인덱스를 유지합니다. 기존 회원 행과 탈퇴 이력을 보존하며, 구버전의 이메일 검사 때문에 탈퇴 후 재가입은 다시 제한됩니다.
- 이전 DB 스키마까지 복원하려면 먼저 같은 이메일을 공유하는 행을 확인합니다. 아래 조회에 결과가 있으면 전체 이메일 고유 제약을 복원하기 전에 데이터 복구 계획을 확정해야 합니다. 활성 계정과 탈퇴 이력, 각 행을 참조하는 데이터를 함께 보존할 방법이나 복원 시점 이후의 변경을 조정할 방법이 필요합니다.

```sql
SELECT email, count(*) AS member_count
FROM public.members
GROUP BY email
HAVING count(*) > 1;
```

## MAJU-156 로그인 세션 Redis 전환 배포

기존 SQL 세션과 Redis 세션은 서로 다른 저장소에서 검증하고 폐기합니다. 따라서 전환 및 롤백 시 모든 구버전·신버전 인스턴스의 인증 요청을 중단하고 진행 중인 요청까지 종료한 후 세션을 폐기해야 합니다. 전환 후 기존 사용자는 다시 로그인합니다.

### 기존 DB에서 Redis 기반 백엔드로 전환하는 순서

1. Redis 서버를 실행하고 `REDIS_HOST`, `REDIS_PORT`, `REDIS_USERNAME`, `REDIS_PASSWORD`를 설정한 후 인증 연결을 확인합니다.
2. 모든 기존 백엔드 인스턴스로 향하는 트래픽을 차단하고 진행 중인 요청이 끝나면 구버전 인스턴스를 종료합니다. 새로운 인증 요청을 처리하는 인스턴스가 없어야 합니다.
3. 기존 PostgreSQL DB에 `public.login_sessions` 테이블이 있는 경우 아래 첫 번째 마이그레이션을 적용합니다. SQL 세션을 전체 폐기하고 기존 행을 보존합니다.

   | 적용 순서 | SQL 파일 | 적용 시점 |
   | --- | --- | --- |
   | 1 | [revoke_legacy_login_sessions.sql](docs/sql/migration/revoke_legacy_login_sessions.sql) | 구버전 요청 종료 후, 신버전 트래픽 재개 전 |
   | 2 | [drop_login_sessions.sql](docs/sql/migration/drop_login_sessions.sql) | Redis 전환 검증 및 롤백 기간 종료 이후 |

   첫 번째 SQL 적용 후 폐기되지 않은 기존 세션이 0건인지 확인합니다.

   ```sql
   SELECT count(*) FROM public.login_sessions WHERE revoked_at IS NULL;
   ```

4. 아래 Redis 세션 폐기 명령을 실행합니다. 이전 Redis 배포에서 남은 세션을 포함해 MAJU 로그인 세션을 모두 폐기합니다. 신규 Redis 환경에서는 성공 후 삭제할 Key가 없을 수 있습니다.
5. Redis 기반 백엔드를 배포하고 로그인, JWT 인증, 로그아웃, 비밀번호 변경, 회원 탈퇴 동작을 확인한 뒤 신버전으로만 트래픽을 재개합니다.
6. 롤백 기간 동안 기존 SQL 세션 테이블을 보관합니다. 안정화 이후 표의 두 번째 마이그레이션을 별도로 실행합니다. 폐기되지 않은 SQL 세션이 남아 있으면 테이블 삭제가 실패하므로 먼저 1번 마이그레이션을 확인합니다.

신규 DB를 구성할 때는 Redis 기반 백엔드에 필요한 `docs/sql/create`의 테이블을 생성합니다. 기존 `login_sessions` 테이블이 없으면 전환용 SQL 두 개를 적용할 필요가 없습니다.

### Redis 세션 폐기 명령 (EC2 Docker 환경)

모든 백엔드 인스턴스의 인증 요청을 종료한 상태에서 실행합니다. Docker 컨테이너 이름 `maju-redis`와 Redis DB 번호 `0`을 현재 배포 설정에 맞게 확인합니다. `REDIS_USERNAME`과 `REDIS_PASSWORD`에는 배포 환경의 실제 인증 정보를 사용합니다.

```bash
(
  set -e
  : "${REDIS_USERNAME:?REDIS_USERNAME 설정 필요}"
  : "${REDIS_PASSWORD:?REDIS_PASSWORD 설정 필요}"
  export REDISCLI_AUTH="$REDIS_PASSWORD"
  docker exec -i -e REDISCLI_AUTH maju-redis sh -s -- "$REDIS_USERNAME" 0 \
    < docs/redis/revoke_login_sessions.sh
)
```

위 [세션 폐기 스크립트](docs/redis/revoke_login_sessions.sh)는 `auth:session:*`와 `auth:member:*:sessions` Key만 삭제하고 각 패턴의 Key가 남아 있지 않은지 검증합니다. 오류 또는 실패 메시지가 나오면 원인을 해결하고 다시 실행한 뒤 트래픽을 재개합니다.

### SQL 기반 백엔드로 롤백하는 순서

1. 모든 Redis 기반 백엔드 인스턴스로 향하는 트래픽을 차단하고 진행 중인 요청이 끝나면 신버전 인스턴스를 종료합니다.
2. SQL 세션 테이블 보관 여부를 확인합니다.

   ```sql
   SELECT to_regclass('public.login_sessions');
   ```

   테이블이 삭제된 상태라면 [restore_login_sessions.sql](docs/sql/rollback/restore_login_sessions.sql)을 실행해 이전 버전에 필요한 빈 테이블과 인덱스를 생성합니다. 기존 세션 데이터의 백업에서 복원하지 않도록 합니다.

3. [revoke_legacy_login_sessions.sql](docs/sql/migration/revoke_legacy_login_sessions.sql)을 다시 실행하고 `revoked_at IS NULL`인 행이 0건인지 확인합니다. 전환 이전에 발급한 SQL JWT가 롤백 이후 다시 유효해지는 것을 방지합니다.
4. 위 Redis 세션 폐기 명령을 실행하고 성공을 확인합니다. 이후 Redis 기반 백엔드로 재전환할 때에도 같은 폐기 절차를 반복합니다.
5. SQL 기반 백엔드를 실행하고 인증을 확인한 뒤 해당 버전으로만 트래픽을 재개합니다. 사용자는 다시 로그인합니다.
