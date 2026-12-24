local codeKey, tokenKey = KEYS[1], KEYS[2]
local issueId, candidateHmac = ARGV[1], ARGV[2]
local failureLimit, emailHash, tokenTtl = tonumber(ARGV[3]), ARGV[4], ARGV[5]
local verified, invalid, expired, collision = 1, 0, -1, -2

if redis.call('HGET', codeKey, 'issue') ~= issueId then return expired end
if redis.call('HGET', codeKey, 'hmac') ~= candidateHmac then
    if redis.call('HINCRBY', codeKey, 'failures', 1) >= failureLimit then
        redis.call('DEL', codeKey)
        return expired
    end
    return invalid
end

-- Reset precheck counts failures but leaves a matching code for atomic consumption under the member lock.
if not tokenKey and ARGV[4] == 'check' then return verified end
if tokenKey and not redis.call('SET', tokenKey, emailHash, 'EX', tokenTtl, 'NX') then
    return collision
end
redis.call('DEL', codeKey)
return verified
