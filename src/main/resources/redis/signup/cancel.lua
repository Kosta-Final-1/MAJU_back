local codeKey, cooldownKey = KEYS[1], KEYS[2]
local issueId = ARGV[1]

-- 늦게 도착한 실패 응답이 새 발급 건의 대기 시간을 지우지 않도록 한다.
if redis.call('HGET', codeKey, 'issue') == issueId then
    redis.call('DEL', codeKey)
end
if redis.call('GET', cooldownKey) == issueId then
    redis.call('DEL', cooldownKey)
end
return 1
