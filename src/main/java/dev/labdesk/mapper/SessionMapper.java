package dev.labdesk.mapper;

import java.time.Duration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class SessionMapper {
    private static final String PREFIX = "labdesk:session:";
    private final StringRedisTemplate redis;

    public SessionMapper(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void save(String token, long userId) {
        redis.opsForValue().set(PREFIX + token, Long.toString(userId), Duration.ofHours(2));
    }

    public Long findUserId(String token) {
        String value = redis.opsForValue().get(PREFIX + token);
        return value == null ? null : Long.valueOf(value);
    }

    public void delete(String token) {
        redis.delete(PREFIX + token);
    }
}
