-- KEYS[1]: 세션 Hash, KEYS[2]: 회원별 세션 Set
-- ARGV: 세션 ID, 회원 ID
local owner = redis.call('HGET', KEYS[1], 'memberId')
local indexed = redis.call('SISMEMBER', KEYS[2], ARGV[1])

if owner == ARGV[2] then
    redis.call('DEL', KEYS[1])
end

-- 이미 만료된 세션의 인덱스도 정리합니다.
if indexed == 1 then
    redis.call('SREM', KEYS[2], ARGV[1])
end

return 1
