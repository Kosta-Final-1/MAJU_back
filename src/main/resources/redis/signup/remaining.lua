-- Read both timers for the same issue, even when a resend races with SMTP.
if redis.call('HGET', KEYS[1], 'issue') ~= ARGV[1] then return {} end
return {redis.call('PTTL', KEYS[1]), redis.call('PTTL', KEYS[2])}
