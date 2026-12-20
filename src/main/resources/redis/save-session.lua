-- KEYS[1] 활성 세션, KEYS[2] 처리한 세션 ID
-- ARGV 세션 ID, 발급 시각, JWT 만료 시각(ms), 저장 실행 기한(ms)
local now = redis.call('TIME')
local nowMillis = tonumber(now[1]) * 1000 + math.floor(tonumber(now[2]) / 1000)
-- 타임아웃 뒤 처음 실행된 요청도 발급 이력과 기존 세션을 변경하지 않습니다.
if tonumber(ARGV[4]) <= nowMillis or tonumber(ARGV[3]) <= nowMillis then
    return 0
end

-- Lua 실행 오류는 쓰기를 롤백하지 않으므로 교체 전에 삭제 권한을 확인합니다.
local previous = redis.call('HKEYS', KEYS[1])
if #previous > 0 and not redis.acl_check_cmd('HDEL', KEYS[1], previous[1]) then
    return redis.error_reply('Session replacement requires HDEL')
end

-- 로그아웃이나 교체 후에도 원래 만료 시각까지 같은 저장 명령을 거부합니다.
-- 기록은 인증에 쓰지 않으며, 활성 세션 쓰기가 실패해도 이전 세션은 유지됩니다.
if redis.call('HSETEX', KEYS[2], 'FNX', 'PXAT', ARGV[3], 'FIELDS', 1, ARGV[1], '1') ~= 1 then
    return 0
end

-- 새 세션 저장이 거부되면 기존 세션은 유지합니다.
local saved = redis.call('HSETEX', KEYS[1], 'FNX', 'PXAT', ARGV[3], 'FIELDS', 1, ARGV[1], ARGV[2])
if saved == 1 then
    for _, sessionId in ipairs(previous) do
        redis.call('HDEL', KEYS[1], sessionId)
    end
end
return saved
