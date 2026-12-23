local tokenKey, emailHash = KEYS[1], ARGV[1]
local consumed, mismatch, missing = 1, 0, -1

local owner = redis.call('GET', tokenKey)
if not owner then return missing end
if owner ~= emailHash then return mismatch end
redis.call('DEL', tokenKey)
return consumed
