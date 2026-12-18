-- KEYS[1]: 회원별 세션 Set, KEYS[2]: 현재 세션 Hash
-- ARGV: 세션 Key 접두사, 현재 세션 ID, 회원 ID
if redis.call('HGET', KEYS[2], 'memberId') ~= ARGV[3] then
    return -1
end

local sessions = redis.call('SMEMBERS', KEYS[1])
local count = 0

for _, sessionId in ipairs(sessions) do
    if sessionId ~= ARGV[2] then
        local sessionKey = ARGV[1] .. sessionId
        if redis.call('HGET', sessionKey, 'memberId') == ARGV[3] then
            redis.call('DEL', sessionKey)
            count = count + 1
        end
        redis.call('SREM', KEYS[1], sessionId)
    end
end

return count
