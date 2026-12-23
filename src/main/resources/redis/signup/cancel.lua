if redis.call('HGET', KEYS[1], 'issue') == ARGV[1] then
    redis.call('DEL', KEYS[1])
end
if redis.call('GET', KEYS[2]) == ARGV[1] then
    redis.call('DEL', KEYS[2])
end
return 1
