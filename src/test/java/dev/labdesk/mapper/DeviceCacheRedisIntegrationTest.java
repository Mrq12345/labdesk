package dev.labdesk.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.labdesk.entity.Device;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;

@EnabledIfSystemProperty(named = "lab.redis.integration", matches = "true")
class DeviceCacheRedisIntegrationTest {
    private LettuceConnectionFactory factory;
    private StringRedisTemplate redis;
    private DeviceCacheMapper cache;
    private final String prefix = "labdesk:test:{" + UUID.randomUUID() + "}";

    @BeforeEach
    void setUp() {
        factory = new LettuceConnectionFactory("127.0.0.1", 6379);
        factory.afterPropertiesSet();
        redis = new StringRedisTemplate(factory);
        cache = new DeviceCacheMapper(redis, new ObjectMapper(), 300, prefix);
    }

    @AfterEach
    void close() {
        try {
            redis.delete(List.of(prefix + ":generation", prefix + ":list"));
        } finally {
            factory.destroy();
        }
    }

    @Test
    void usesTtlAndPreservesKnownGeneration() {
        var snapshot = cache.read();
        var devices = List.of(new Device(8, "显微镜", true));
        assertThat(snapshot.devices()).isNull();
        assertThat(cache.fill(snapshot.generation(), devices)).isTrue();
        assertThat(cache.read().devices()).isEqualTo(devices);
        assertThat(redis.getExpire(prefix + ":list", TimeUnit.SECONDS)).isBetween(299L, 360L);
        assertThat(redis.getExpire(prefix + ":generation")).isEqualTo(-1L);
    }

    @Test
    void rejectsOldGenerationAndCachesEmptyList() {
        var snapshot = cache.read();
        cache.invalidate();
        assertThat(cache.fill(snapshot.generation(), List.of(new Device(9, "旧名称", true)))).isFalse();
        assertThat(cache.fill(cache.read().generation(), List.of())).isTrue();
        assertThat(cache.read().devices()).isEmpty();
    }

    @Test
    void discardsOrphanPayloadAndTreatsMalformedJsonAsMiss() {
        redis.opsForValue().set(prefix + ":list", "[]");
        assertThat(cache.read().devices()).isNull();
        assertThat(redis.hasKey(prefix + ":list")).isFalse();
        redis.opsForValue().set(prefix + ":list", "[bad");
        assertThat(cache.read().devices()).isNull();
    }
}
