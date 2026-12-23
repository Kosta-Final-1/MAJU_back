-- KEYS: code, token. ARGV: issue, candidate HMAC, limit, email digest, token TTL.
if redis.call('HGET', KEYS[1], 'issue') ~= ARGV[1] then return -1 end
if redis.call('HGET', KEYS[1], 'hmac') ~= ARGV[2] then
    if redis.call('HINCRBY', KEYS[1], 'failures', 1) >= tonumber(ARGV[3]) then
        redis.call('DEL', KEYS[1])
        return -1
    end
    return 0
end
if not redis.call('SET', KEYS[2], ARGV[4], 'EX', ARGV[5], 'NX') then return -2 end
redis.call('DEL', KEYS[1])
return 1
