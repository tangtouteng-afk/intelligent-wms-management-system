package com.wms.service;

import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 登录防暴力破解限流服务：
 * <ul>
 *   <li>优先使用 Redis 计数与 TTL 自动过期，支持多实例共享锁定状态；</li>
 *   <li>Redis 未启用或发生异常时，自动降级为进程内滑动窗口计数，保证核心登录链路可用。</li>
 * </ul>
 */
@Log4j2
@Service
public class LoginRateLimitService {

    private static final String KEY_PREFIX = "wms:auth:login-fail:";

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final int maxAttempts;
    private final long lockSeconds;

    private final ConcurrentHashMap<String, LocalWindow> localWindows = new ConcurrentHashMap<>();

    public LoginRateLimitService(
            ObjectProvider<StringRedisTemplate> redisTemplateProvider,
            @Value("${wms.security.login-max-attempts:5}") int maxAttempts,
            @Value("${wms.security.login-lock-seconds:300}") long lockSeconds) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.maxAttempts = Math.max(1, maxAttempts);
        this.lockSeconds = Math.max(10, lockSeconds);
    }

    /**
     * 校验账号是否处于登录锁定状态；返回剩余锁定秒数（0 表示允许尝试）。
     */
    public long getRemainingLockSeconds(String username) {
        String key = normalizeKey(username);
        if (key == null) {
            return 0L;
        }
        StringRedisTemplate redis = getRedis();
        if (redis != null) {
            try {
                String val = redis.opsForValue().get(key);
                if (val == null) {
                    return 0L;
                }
                int count = Integer.parseInt(val);
                if (count < maxAttempts) {
                    return 0L;
                }
                Long ttl = redis.getExpire(key);
                return (ttl != null && ttl > 0) ? ttl : lockSeconds;
            } catch (Exception e) {
                log.warn("Redis 登录限流查询降级为本地内存: {}", e.getMessage());
            }
        }
        return getLocalRemainingLockSeconds(key);
    }

    /**
     * 记录一次登录失败，返回当前窗口内累计失败次数。
     */
    public int recordFailure(String username) {
        String key = normalizeKey(username);
        if (key == null) {
            return 0;
        }
        StringRedisTemplate redis = getRedis();
        if (redis != null) {
            try {
                Long count = redis.opsForValue().increment(key);
                if (count != null && count == 1L) {
                    redis.expire(key, Duration.ofSeconds(lockSeconds));
                }
                return count == null ? 1 : count.intValue();
            } catch (Exception e) {
                log.warn("Redis 登录限流写入降级为本地内存: {}", e.getMessage());
            }
        }
        return recordLocalFailure(key);
    }

    /**
     * 登录成功后清除失败计数。
     */
    public void clearFailures(String username) {
        String key = normalizeKey(username);
        if (key == null) {
            return;
        }
        localWindows.remove(key);
        StringRedisTemplate redis = getRedis();
        if (redis != null) {
            try {
                redis.delete(key);
            } catch (Exception e) {
                log.warn("Redis 登录限流清理失败（已忽略）: {}", e.getMessage());
            }
        }
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    private StringRedisTemplate getRedis() {
        return redisTemplateProvider == null ? null : redisTemplateProvider.getIfAvailable();
    }

    private String normalizeKey(String username) {
        if (username == null) {
            return null;
        }
        String trimmed = username.trim().toLowerCase(Locale.ROOT);
        return trimmed.isEmpty() ? null : KEY_PREFIX + trimmed;
    }

    private long getLocalRemainingLockSeconds(String key) {
        long now = System.currentTimeMillis();
        LocalWindow window = localWindows.get(key);
        if (window == null) {
            return 0L;
        }
        if (now >= window.expireAtMs) {
            localWindows.remove(key, window);
            return 0L;
        }
        if (window.count < maxAttempts) {
            return 0L;
        }
        return Math.max(1L, (window.expireAtMs - now + 999L) / 1000L);
    }

    private int recordLocalFailure(String key) {
        long now = System.currentTimeMillis();
        long expireAt = now + lockSeconds * 1000L;
        LocalWindow updated = localWindows.compute(key, (k, existing) -> {
            if (existing == null || now >= existing.expireAtMs) {
                return new LocalWindow(1, expireAt);
            }
            return new LocalWindow(existing.count + 1, existing.expireAtMs);
        });
        return updated.count;
    }

    private static final class LocalWindow {
        final int count;
        final long expireAtMs;

        LocalWindow(int count, long expireAtMs) {
            this.count = count;
            this.expireAtMs = expireAtMs;
        }
    }
}
