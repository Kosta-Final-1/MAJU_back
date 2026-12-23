-- KEYS: code, cooldown. ARGV: issue, HMAC, code TTL, cooldown TTL.
if not redis.call('SET', KEYS[2], ARGV[1], 'EX', ARGV[4], 'NX') then
    return 0
end
redis.call('HSET', KEYS[1], 'issue', ARGV[1], 'hmac', ARGV[2], 'failures', 0)
redis.call('EXPIRE', KEYS[1], ARGV[3])
return 1
