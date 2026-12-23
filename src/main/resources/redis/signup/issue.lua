-- KEYS: code, cooldown, hourly issues. Return milliseconds to wait, or zero on success.
local wait = math.max(0, redis.call('PTTL', KEYS[2]))
if tonumber(redis.call('GET', KEYS[3]) or '0') >= tonumber(ARGV[5]) then
    wait = math.max(wait, redis.call('PTTL', KEYS[3]), 1)
end
if wait > 0 then return wait end

-- Count accepted issues only. Rollback of SMTP delivery keeps this quota.
if redis.call('INCR', KEYS[3]) == 1 then
    redis.call('EXPIRE', KEYS[3], ARGV[6])
end
redis.call('SET', KEYS[2], ARGV[1], 'EX', ARGV[4])
redis.call('HSET', KEYS[1], 'issue', ARGV[1], 'hmac', ARGV[2], 'failures', 0)
redis.call('EXPIRE', KEYS[1], ARGV[3])
return 0
