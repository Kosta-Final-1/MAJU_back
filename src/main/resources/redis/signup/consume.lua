local owner = redis.call('GET', KEYS[1])
if not owner then return -1 end
if owner ~= ARGV[1] then return 0 end
redis.call('DEL', KEYS[1])
return 1
