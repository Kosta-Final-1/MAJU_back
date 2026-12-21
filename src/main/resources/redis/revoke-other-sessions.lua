-- 현재 세션을 다시 검증하고 해당 필드의 기존 만료 시각을 유지합니다.
if redis.call('HEXISTS', KEYS[1], ARGV[1]) == 0 then
    return -1
end

local removed = 0
for _, sessionId in ipairs(redis.call('HKEYS', KEYS[1])) do
    if sessionId ~= ARGV[1] then
        removed = removed + redis.call('HDEL', KEYS[1], sessionId)
    end
end
return removed
