# MAJU 백엔드

JDK 21, Gradle Wrapper, PostgreSQL 17을 사용합니다.   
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

<!-- coderabbit-ai-generated:v1 -->

<!-- coderabbit-ai-generated-section:v1:aaa0a19eddac76983e9cb06ef05992631d9be61b305338d33a5707e9b13b2b2b -->

## 페르소나 성격·말투 선택지 배포

1. 기존 PostgreSQL DB에는 새 백엔드를 배포하기 전에 [페르소나 선택지 마이그레이션](docs/sql/migration/add_persona_category_options.sql)을 적용합니다. 기존 `status` 제약을 먼저 교체한 뒤, 없는 성격·말투 선택지만 추가합니다. 기존 행과 ID는 유지됩니다.
2. 마이그레이션이 성공적으로 커밋된 것을 확인한 뒤 새 백엔드를 배포합니다.

신규 DB를 초기화할 때는 [카테고리 생성 SQL](docs/sql/create/create_persona_categories.sql)에 제약과 선택지가 포함되어 있으므로 이 마이그레이션을 따로 적용할 필요가 없습니다.

<!-- /coderabbit-ai-generated:v1 -->
