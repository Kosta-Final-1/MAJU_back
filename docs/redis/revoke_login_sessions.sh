#!/bin/sh
set -eu

# 모든 백엔드의 인증 요청 처리가 종료된 상태에서 Redis 컨테이너 안에서 실행합니다.
: "${REDISCLI_AUTH:?Redis 비밀번호를 REDISCLI_AUTH 환경변수로 설정해야 합니다.}"
username=${1:?Redis 사용자 이름을 지정해야 합니다.}
database=${2:?Redis 데이터베이스 번호를 지정해야 합니다.}
case "$database" in
    ''|*[!0-9]*) echo 'Redis 데이터베이스 번호가 올바르지 않습니다.' >&2; exit 1 ;;
esac

redis_cli() {
    redis-cli -e --raw --user "$username" -n "$database" "$@"
}

if [ "$(redis_cli PING)" != 'PONG' ]; then
    echo 'Redis 연결 또는 인증 실패' >&2
    exit 1
fi

keys=$(mktemp)
trap 'rm -f "$keys"' EXIT

for pattern in 'auth:session:*' 'auth:member:*:sessions'; do
    redis_cli --scan --pattern "$pattern" > "$keys"
    while IFS= read -r key; do
        redis_cli UNLINK "$key" > /dev/null
    done < "$keys"
done

# 중간 실패 또는 예상치 못한 세션 생성이 있으면 트래픽 재개 전에 확인할 수 있도록 실패합니다.
for pattern in 'auth:session:*' 'auth:member:*:sessions'; do
    redis_cli --scan --pattern "$pattern" > "$keys"
    if [ -s "$keys" ]; then
        echo "Redis 세션 폐기 확인 실패: $pattern" >&2
        exit 1
    fi
done

echo 'Redis 로그인 세션 및 회원별 세션 목록 폐기 완료'
