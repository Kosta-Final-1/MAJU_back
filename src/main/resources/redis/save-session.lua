-- KEYS[1]: 세션 Hash, KEYS[2]: 회원별 세션 Set
-- ARGV: 회원 ID, 발급 시각, 만료 시각(ms), 세션 ID, 세션 Key 접두사
local now = redis.call('TIME')
local nowMillis = tonumber(now[1]) * 1000 + math.floor(tonumber(now[2]) / 1000)

if tonumber(ARGV[3]) <= nowMillis or redis.call('EXISTS', KEYS[1]) == 1 then
    return 0
end

-- 만료된 세션 ID가 회원별 Set에 남아 있다면 정리합니다.
local sessions = redis.call('SMEMBERS', KEYS[2])
for _, sessionId in ipairs(sessions) do
    if redis.call('EXISTS', ARGV[5] .. sessionId) == 0 then
        redis.call('SREM', KEYS[2], sessionId)
    end
end

redis.call('HSET', KEYS[1], 'memberId', ARGV[1], 'createdAt', ARGV[2])
redis.call('PEXPIREAT', KEYS[1], ARGV[3])
redis.call('SADD', KEYS[2], ARGV[4])

-- 기존 세션보다 회원별 Set이 먼저 만료되지 않도록 TTL을 연장합니다.
local sessionTtl = redis.call('PTTL', KEYS[1])
local memberTtl = redis.call('PTTL', KEYS[2])
if memberTtl < sessionTtl then
    redis.call('PEXPIRE', KEYS[2], sessionTtl)
end

return 1
