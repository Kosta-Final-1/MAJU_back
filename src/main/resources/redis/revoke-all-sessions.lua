-- KEYS[1]: 회원별 세션 Set
-- ARGV: 세션 Key 접두사, 회원 ID
local sessions = redis.call('SMEMBERS', KEYS[1])
local ownedSessions = {}

-- 모든 세션의 소유자를 확인한 뒤 삭제하여 조회 오류로 인한 부분 폐기를 줄입니다.
for _, sessionId in ipairs(sessions) do
    local sessionKey = ARGV[1] .. sessionId
    if redis.call('HGET', sessionKey, 'memberId') == ARGV[2] then
        table.insert(ownedSessions, sessionKey)
    end
end

for _, sessionKey in ipairs(ownedSessions) do
    redis.call('DEL', sessionKey)
end

redis.call('DEL', KEYS[1])

return #sessions
