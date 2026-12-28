# Redis 로그인 세션 운영 · 배포 가이드

> 원래 README에 있던 내용을 옮긴 문서입니다. 명령어의 파일 경로는 저장소 루트에서 실행하는 기준입니다.

JDK 21, Gradle Wrapper, PostgreSQL 17, Redis 8.2.13을 사용합니다.

환경변수 값은 application.properties.example문서를 확인해주신 다음에 apiod(오태호)에게 문의를 해주세요.

## 로컬 로그인 세션

- 세션 전용 Redis 8.2.13을 `127.0.0.1:6379`에서 실행합니다. 앱은 DB 0, 테스트는 DB 1을 사용합니다. 별도 Redis 데이터와 공유하지 않습니다.
- 새 컨테이너는 기존 RDB나 AOF가 없는 볼륨에서 시작하고 ACL 파일만 준비합니다. 아래 예시의 볼륨에는 Redis 사용자가 읽을 수 있는 `maju-users.acl`이 있어야 합니다. 비밀번호는 환경변수로만 전달합니다.
- 세션을 디스크에 저장하지 않으므로 Redis를 재시작하면 모든 기기에서 재로그인해야 합니다. `CONFIG GET save appendonly`에서 save는 빈 문자열, appendonly는 no인지 확인합니다.

```sh
docker run -d --name maju-redis -p 127.0.0.1:6379:6379 -v maju-session-82-local:/data redis:8.2.13 redis-server --aclfile /data/maju-users.acl --save "" --appendonly no --maxmemory-policy noeviction
```

연결 제한은 `REDIS_CONNECT_TIMEOUT`(기본 2초), 명령 제한은 `REDIS_TIMEOUT`(기본 1초)으로 설정합니다. Redis 장애로 세션을 확인하거나 변경할 수 없으면 HTTP 503과 `AUTH_SESSION_STORE_UNAVAILABLE`을 반환합니다. 이때 클라이언트는 토큰을 유지합니다. 만료되거나 폐기된 세션은 HTTP 401을 반환합니다.

### 로그인 재실행과 회원 잠금

- Redis의 `auth:member:v2:<memberId>:issued`에는 처리한 세션 UUID만 원래 JWT 만료 시각까지 남습니다. 중복 저장을 거부하기 위한 기록으로, 인증은 `:sessions`에서만 확인합니다. 로그아웃이나 탈퇴 후에도 재실행 방지 기록은 만료될 때까지 유지합니다. 로그인 빈도에 따라 메모리 사용량이 늘어납니다.
- Lettuce는 연결을 복구하되 연결이 끊긴 동안 새 명령을 대기열에 넣지 않습니다. 현재 공용 클라이언트의 EVAL, EVALSHA, HDEL, DEL은 재연결 후 자동 재전송하지 않습니다. 이후 다른 기능에 같은 클라이언트를 사용한다면 이 정책을 확인합니다.
- 회원 행 잠금은 인증 및 회원 변경 트랜잭션에서 한 번 획득합니다. PostgreSQL에서는 `app.security.auth-lock-timeout`(기본 3초)으로 각 잠금 획득의 대기 시간을 제한합니다. 트랜잭션 종료 시 이전 설정으로 복구됩니다. 잠금 대기 실패 시 HTTP 503을 반환하며, 변경 전 세션은 유지됩니다.

## 회원 재가입 및 비밀번호 변경 배포

1. 기존 PostgreSQL DB에 [재가입 마이그레이션](./sql/migration/allow_signup_after_member_withdrawal.sql)을 적용합니다.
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

### Redis 세션 저장 방식과 배포 전 확인

- 회원별 Hash `auth:member:v2:<memberId>:sessions`에 세션 UUID를 필드로, 발급 시각을 값으로 저장합니다. 회원당 활성 세션은 하나입니다. 마지막으로 저장된 세션만 JWT 만료 시각까지 유효하고 이전 토큰은 다음 요청에서 401을 받습니다. 저장 후 응답 유실이나 DB 롤백이 발생하면 이전 세션은 복원하지 않으므로 다시 로그인해야 합니다. Hash 전체에 TTL을 설정하지 않습니다.
- 개발·CI·배포의 기준 이미지는 `redis:8.2.13`입니다. 배포 전 실제 대상에서 인증된 redis-cli로 `INFO server`와 `COMMAND INFO HSETEX`를 확인합니다. 로그인 시 사용하는 HSETEX는 Redis 8.0 이상이 필요합니다. [Redis 장기 지원 정책](https://redis.io/docs/latest/operate/oss_and_stack/install/version-mgmt/)에 따라 8.2 계열의 패치 업데이트는 CI와 배포 설정에 함께 반영합니다. 앱 계정은 Lua 실행, TIME, HSETEX, HEXISTS, HKEYS, HDEL, DEL 권한이 필요합니다. 테스트는 HPEXPIRETIME도 사용합니다.
- 스테이징에서 같은 회원으로 두 번 로그인한 뒤 `HPEXPIRETIME auth:member:v2:<memberId>:sessions FIELDS 2 <sid1> <sid2>` 결과가 첫 필드는 -2(삭제), 두 번째 필드는 새 JWT 만료 시각(ms)인지 확인합니다. 비밀번호 변경 후 현재 세션의 만료 시각은 유지되고 다른 필드는 사라져야 합니다.
- 기존 Redis Hash + Set 버전과 전환할 때도 모든 인스턴스의 요청 처리를 종료하고 아래 세션 폐기 스크립트를 실행합니다. 기존 키와 v2 키 모두 대상입니다. 구버전과 동시 운영하거나 과거 세션 백업을 그대로 복구하면 폐기된 토큰이 다시 인증될 수 있습니다.
- 회원 Hash가 유실되면 해당 회원은 모든 기기에서 재로그인해야 합니다. 세션 전용 Redis에는 noeviction을 권장하며 메모리 부족 시 신규 로그인이 실패할 수 있으므로 메모리와 명령 오류를 모니터링합니다.

### 기존 DB에서 Redis 기반 백엔드로 전환하는 순서

1. Redis 서버를 실행하고 `REDIS_HOST`, `REDIS_PORT`, `REDIS_USERNAME`, `REDIS_PASSWORD`를 설정한 후 인증 연결을 확인합니다.
2. 모든 기존 백엔드 인스턴스로 향하는 트래픽을 차단하고 진행 중인 요청이 끝나면 구버전 인스턴스를 종료합니다. 새로운 인증 요청을 처리하는 인스턴스가 없어야 합니다.
3. 기존 PostgreSQL DB에 `public.login_sessions` 테이블이 있는 경우 아래 첫 번째 마이그레이션을 적용합니다. SQL 세션을 전체 폐기하고 기존 행을 보존합니다.

   | 적용 순서 | SQL 파일 | 적용 시점 |
   | --- | --- | --- |
   | 1 | [revoke_legacy_login_sessions.sql](./sql/migration/revoke_legacy_login_sessions.sql) | 구버전 요청 종료 후, 신버전 트래픽 재개 전 |
   | 2 | [drop_login_sessions.sql](./sql/migration/drop_login_sessions.sql) | Redis 전환 검증 및 롤백 기간 종료 이후 |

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

위 [세션 폐기 스크립트](./redis/revoke_login_sessions.sh)는 `auth:session:*`와 `auth:member:*:sessions` Key만 삭제하고 각 패턴의 Key가 남아 있지 않은지 검증합니다. 오류 또는 실패 메시지가 나오면 원인을 해결하고 다시 실행한 뒤 트래픽을 재개합니다.

### SQL 기반 백엔드로 롤백하는 순서

1. 모든 Redis 기반 백엔드 인스턴스로 향하는 트래픽을 차단하고 진행 중인 요청이 끝나면 신버전 인스턴스를 종료합니다.
2. SQL 세션 테이블 보관 여부를 확인합니다.

   ```sql
   SELECT to_regclass('public.login_sessions');
   ```

   테이블이 삭제된 상태라면 [restore_login_sessions.sql](./sql/rollback/restore_login_sessions.sql)을 실행해 이전 버전에 필요한 빈 테이블과 인덱스를 생성합니다. 기존 세션 데이터의 백업에서 복원하지 않도록 합니다.

3. [revoke_legacy_login_sessions.sql](./sql/migration/revoke_legacy_login_sessions.sql)을 다시 실행하고 `revoked_at IS NULL`인 행이 0건인지 확인합니다. 전환 이전에 발급한 SQL JWT가 롤백 이후 다시 유효해지는 것을 방지합니다.
4. 위 Redis 세션 폐기 명령을 실행하고 성공을 확인합니다. 이후 Redis 기반 백엔드로 재전환할 때에도 같은 폐기 절차를 반복합니다.
5. SQL 기반 백엔드를 실행하고 인증을 확인한 뒤 해당 버전으로만 트래픽을 재개합니다. 사용자는 다시 로그인합니다.

### Redis 접속 장애 중 SQL 긴급 롤백

Redis에 연결할 수 없을 때는 위 1~3단계를 완료하고 Redis 기반 서버의 재시작 및 트래픽 유입을 차단한 상태에서만 4단계를 보류할 수 있습니다. SQL 기반 서버만 열고 재로그인과 이전 JWT 거부를 확인합니다. Redis 복구 후에는 모든 인증 요청을 중단한 상태에서 SQL과 Redis 세션 폐기 및 검증을 모두 마친 뒤에만 Redis 버전을 다시 엽니다.
