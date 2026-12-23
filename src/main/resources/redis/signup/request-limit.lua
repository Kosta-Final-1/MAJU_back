local ipKey = KEYS[1]
local requestLimit, windowTtl = tonumber(ARGV[1]), ARGV[2]

-- 중복 확인 전에 거절된 요청까지 집계한다.
local count = redis.call('INCR', ipKey)
if count == 1 then redis.call('EXPIRE', ipKey, windowTtl) end
if count > requestLimit then return math.max(1, redis.call('PTTL', ipKey)) end
return 0
