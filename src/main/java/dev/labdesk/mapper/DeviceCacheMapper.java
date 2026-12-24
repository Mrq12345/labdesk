package dev.labdesk.mapper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.labdesk.entity.Device;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

@Repository
public class DeviceCacheMapper {
    private static final Logger log = LoggerFactory.getLogger(DeviceCacheMapper.class);
    private static final DefaultRedisScript<List> READ = new DefaultRedisScript<>("""
        local generation = redis.call('GET', KEYS[1])
        if not generation then
            generation = ARGV[1]
            redis.call('SET', KEYS[1], generation)
            redis.call('DEL', KEYS[2])
        end
        return {generation, redis.call('GET', KEYS[2]) or ''}
        """, List.class);
    private static final DefaultRedisScript<Long> FILL = new DefaultRedisScript<>("""
        if redis.call('GET', KEYS[1]) ~= ARGV[1] then return 0 end
        redis.call('SET', KEYS[2], ARGV[2], 'EX', ARGV[3])
        return 1
        """, Long.class);
    private static final DefaultRedisScript<Long> INVALIDATE = new DefaultRedisScript<>("""
        redis.call('SET', KEYS[1], ARGV[1])
        return redis.call('DEL', KEYS[2])
        """, Long.class);

    public record Snapshot(String generation, List<Device> devices) {}

    private final StringRedisTemplate redis;
    private final ObjectMapper json;
    private final int ttl;
    private final List<String> keys;

    public DeviceCacheMapper(StringRedisTemplate redis, ObjectMapper json,
                             @Value("${lab.cache.devices.ttl-seconds}") int ttl,
                             @Value("${lab.cache.devices.key-prefix}") String keyPrefix) {
        if (ttl < 1 || ttl > 86400) throw new IllegalArgumentException("Device cache TTL must be 1–86400 seconds");
        this.redis = redis;
        this.json = json;
        this.ttl = ttl;
        this.keys = List.of(keyPrefix + ":generation", keyPrefix + ":list");
    }

    public Snapshot read() {
        List<?> values;
        try {
            values = redis.execute(READ, keys, UUID.randomUUID().toString());
        } catch (DataAccessException error) {
            log.warn("Device cache read failed ({})", error.getClass().getSimpleName());
            return new Snapshot(null, null);
        }
        if (values == null || values.size() != 2) return new Snapshot(null, null);
        String generation = (String) values.get(0);
        String payload = (String) values.get(1);
        if (payload == null || payload.isEmpty()) return new Snapshot(generation, null);
        try {
            return new Snapshot(generation, List.copyOf(json.readValue(payload, new TypeReference<List<Device>>() {})));
        } catch (JsonProcessingException | NullPointerException error) {
            log.warn("Device cache JSON invalid ({})", error.getClass().getSimpleName());
            return new Snapshot(generation, null);
        }
    }

    public boolean fill(String generation, List<Device> devices) {
        if (generation == null) return false;
        long seconds = ttl + ThreadLocalRandom.current().nextInt(ttl / 5 + 1);
        try {
            return Long.valueOf(1).equals(redis.execute(FILL, keys, generation,
                    json.writeValueAsString(devices), Long.toString(seconds)));
        } catch (DataAccessException | JsonProcessingException error) {
            log.warn("Device cache fill failed ({})", error.getClass().getSimpleName());
            return false;
        }
    }

    public void invalidate() {
        try {
            redis.execute(INVALIDATE, keys, UUID.randomUUID().toString());
        } catch (DataAccessException error) {
            log.warn("Device cache invalidation failed ({})", error.getClass().getSimpleName());
        }
    }
}
