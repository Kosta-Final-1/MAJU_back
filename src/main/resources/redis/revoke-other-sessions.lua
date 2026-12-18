-- KEYS[1]: 회원별 세션 Set, KEYS[2]: 현재 세션 Hash
-- ARGV: 세션 Key 접두사, 현재 세션 ID, 회원 ID
if redis.call('HGET', KEYS[2], 'memberId') ~= ARGV[3] then
    return -1
end

local sessions = redis.call('SMEMBERS', KEYS[1])
local ownedSessions = {}

-- 폐기 전에 대상 세션들의 소유자를 모두 확인합니다.
for _, sessionId in ipairs(sessions) do
    if sessionId ~= ARGV[2] then
        local sessionKey = ARGV[1] .. sessionId
        if redis.call('HGET', sessionKey, 'memberId') == ARGV[3] then
            table.insert(ownedSessions, sessionKey)
        end
    end
end

for _, sessionKey in ipairs(ownedSessions) do
    redis.call('DEL', sessionKey)
end

for _, sessionId in ipairs(sessions) do
    if sessionId ~= ARGV[2] then
        redis.call('SREM', KEYS[1], sessionId)
    end
end

return #ownedSessions
