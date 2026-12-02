package com.wms.config;

import com.wms.util.IdGenerator;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.time.Duration;

/**
 * 为 {@link IdGenerator} 注册基于 Redis INCR 的分布式按日自增发号器；
 * Redis 不可用或异常时自动降级回本地原子计数器，确保多实例唯一性与高可用。
 */
@Log4j2
@Configuration
public class RedisIdSequenceInitializer {

    private static final String KEY_PREFIX = "wms:seq:";
    private static final Duration KEY_TTL = Duration.ofHours(48);

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;

    public RedisIdSequenceInitializer(ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this.redisTemplateProvider = redisTemplateProvider;
    }

    @PostConstruct
    public void register() {
        IdGenerator.setDistributedSequenceProvider(this::nextRedisSequence);
        log.info("IdGenerator 已注册 Redis 分布式发号器（不可用时自动降级为本地发号）");
    }

    @PreDestroy
    public void unregister() {
        IdGenerator.setDistributedSequenceProvider(null);
    }

    Long nextRedisSequence(String prefix, String day) {
        StringRedisTemplate redis = redisTemplateProvider == null ? null : redisTemplateProvider.getIfAvailable();
        if (redis == null) {
            return null;
        }
        String key = KEY_PREFIX + prefix + ":" + day;
        try {
            Long seq = redis.opsForValue().increment(key);
            if (seq != null && seq == 1L) {
                redis.expire(key, KEY_TTL);
            }
            return seq;
        } catch (Exception e) {
            log.warn("Redis 分布式发号失败，降级为本地发号: key={}, reason={}", key, e.getMessage());
            return null;
        }
    }
}
