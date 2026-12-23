local codeKey, cooldownKey = KEYS[1], KEYS[2]
local emailQuotaKey, pairQuotaKey = KEYS[3], KEYS[4]
local issueId, codeHmac = ARGV[1], ARGV[2]
local codeTtl, cooldownTtl = ARGV[3], ARGV[4]
local emailLimit, windowTtl, pairLimit = tonumber(ARGV[5]), ARGV[6], tonumber(ARGV[7])

local function quotaWait(key, limit)
    if tonumber(redis.call('GET', key) or '0') < limit then return 0 end
    return math.max(1, redis.call('PTTL', key))
end

local function countIssue(key)
    if redis.call('INCR', key) == 1 then
        redis.call('EXPIRE', key, windowTtl)
    end
end

-- 모든 제한이 풀릴 때까지 남은 밀리초를 반환한다.
local wait = math.max(redis.call('PTTL', cooldownKey),
                      quotaWait(emailQuotaKey, emailLimit),
                      quotaWait(pairQuotaKey, pairLimit))
if wait > 0 then return wait end

-- 발급을 허용한 경우에만 집계하고 SMTP 실패 시에도 누적 횟수는 유지한다.
countIssue(emailQuotaKey)
countIssue(pairQuotaKey)
redis.call('SET', cooldownKey, issueId, 'EX', cooldownTtl)
redis.call('HSET', codeKey, 'issue', issueId, 'hmac', codeHmac, 'failures', 0)
redis.call('EXPIRE', codeKey, codeTtl)
return 0
