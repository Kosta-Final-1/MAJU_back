-- KEYS[1]: 회원별 세션 Set
-- ARGV: 세션 Key 접두사, 회원 ID
local sessions = redis.call('SMEMBERS', KEYS[1])

for _, sessionId in ipairs(sessions) do
    local sessionKey = ARGV[1] .. sessionId
    if redis.call('HGET', sessionKey, 'memberId') == ARGV[2] then
        redis.call('DEL', sessionKey)
    end
end

redis.call('DEL', KEYS[1])

return #sessions
