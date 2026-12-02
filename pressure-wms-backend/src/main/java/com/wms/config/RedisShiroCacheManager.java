package com.wms.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authz.SimpleAuthorizationInfo;
import org.apache.shiro.cache.Cache;
import org.apache.shiro.cache.CacheException;
import org.apache.shiro.cache.CacheManager;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 基于 Redis 的 Shiro 授权缓存管理器（支持多实例共享角色/权限缓存，Redis 异常时自动降级为进程内缓存）。
 */
@Log4j2
public class RedisShiroCacheManager implements CacheManager {

    private static final Duration DEFAULT_TTL = Duration.ofMinutes(30);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final ObjectProvider<StringRedisTemplate> redisTemplateProvider;
    private final Duration ttl;
    private final ConcurrentHashMap<String, FallbackRedisCache<?, ?>> caches = new ConcurrentHashMap<>();

    public RedisShiroCacheManager(ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        this(redisTemplateProvider, DEFAULT_TTL);
    }

    RedisShiroCacheManager(ObjectProvider<StringRedisTemplate> redisTemplateProvider, Duration ttl) {
        this.redisTemplateProvider = redisTemplateProvider;
        this.ttl = ttl == null || ttl.isNegative() || ttl.isZero() ? DEFAULT_TTL : ttl;
    }

    @Override
    @SuppressWarnings("unchecked")
    public <K, V> Cache<K, V> getCache(String name) throws CacheException {
        return (Cache<K, V>) caches.computeIfAbsent(name,
                n -> new FallbackRedisCache<>(n, redisTemplateProvider, ttl));
    }

    /**
     * 主动驱逐指定命名空间的本地与 Redis 缓存（用于角色权限变更等全局生效场景）。
     */
    public void evictNamespace(String cacheName) {
        if (cacheName == null) {
            return;
        }
        FallbackRedisCache<?, ?> cache = caches.get(cacheName);
        if (cache != null) {
            cache.clear();
        }
        StringRedisTemplate redis = redisTemplateProvider == null ? null : redisTemplateProvider.getIfAvailable();
        if (redis != null) {
            try {
                Set<String> keys = redis.keys("wms:shiro:" + cacheName + ":*");
                if (keys != null && !keys.isEmpty()) {
                    redis.delete(keys);
                }
            } catch (Exception e) {
                log.warn("Shiro Redis 命名空间驱逐失败（已忽略）: cache={}, reason={}", cacheName, e.getMessage());
            }
        }
    }

    static class FallbackRedisCache<K, V> implements Cache<K, V> {

        private final String cacheName;
        private final ObjectProvider<StringRedisTemplate> redisProvider;
        private final Duration ttl;
        private final ConcurrentHashMap<K, CacheEntry<V>> localFallback = new ConcurrentHashMap<>();

        FallbackRedisCache(String cacheName, ObjectProvider<StringRedisTemplate> redisProvider, Duration ttl) {
            this.cacheName = cacheName;
            this.redisProvider = redisProvider;
            this.ttl = ttl;
        }

        private static final class CacheEntry<V> {
            final V value;
            final long expiresAtMillis;

            CacheEntry(V value, long expiresAtMillis) {
                this.value = value;
                this.expiresAtMillis = expiresAtMillis;
            }

            boolean isExpired() {
                return System.currentTimeMillis() > expiresAtMillis;
            }
        }

        private String redisKey(K key) {
            return "wms:shiro:" + cacheName + ":" + key;
        }

        private StringRedisTemplate getRedis() {
            return redisProvider == null ? null : redisProvider.getIfAvailable();
        }

        @Override
        @SuppressWarnings("unchecked")
        public V get(K key) throws CacheException {
            if (key == null) return null;
            StringRedisTemplate redis = getRedis();
            if (redis != null) {
                try {
                    String json = redis.opsForValue().get(redisKey(key));
                    if (json != null) {
                        SimpleAuthorizationInfo info = deserializeAuthz(json);
                        if (info != null) {
                            return (V) info;
                        }
                    }
                } catch (Exception e) {
                    log.warn("Shiro Redis 缓存读取降级为本地内存: key={}, reason={}", key, e.getMessage());
                }
            }
            CacheEntry<V> entry = localFallback.get(key);
            if (entry == null) {
                return null;
            }
            if (entry.isExpired()) {
                localFallback.remove(key, entry);
                return null;
            }
            return entry.value;
        }

        @Override
        public V put(K key, V value) throws CacheException {
            if (key == null) return null;
            long expiresAt = System.currentTimeMillis() + ttl.toMillis();
            CacheEntry<V> prev = localFallback.put(key, new CacheEntry<>(value, expiresAt));
            StringRedisTemplate redis = getRedis();
            if (redis != null && value instanceof SimpleAuthorizationInfo) {
                try {
                    String json = serializeAuthz((SimpleAuthorizationInfo) value);
                    redis.opsForValue().set(redisKey(key), json, ttl);
                } catch (Exception e) {
                    log.warn("Shiro Redis 缓存写入降级为本地内存: key={}, reason={}", key, e.getMessage());
                }
            }
            return prev == null || prev.isExpired() ? null : prev.value;
        }

        @Override
        public V remove(K key) throws CacheException {
            if (key == null) return null;
            CacheEntry<V> prev = localFallback.remove(key);
            StringRedisTemplate redis = getRedis();
            if (redis != null) {
                try {
                    redis.delete(redisKey(key));
                } catch (Exception e) {
                    log.warn("Shiro Redis 缓存删除失败（已忽略）: key={}, reason={}", key, e.getMessage());
                }
            }
            return prev == null || prev.isExpired() ? null : prev.value;
        }

        @Override
        public void clear() throws CacheException {
            localFallback.clear();
        }

        @Override
        public int size() {
            purgeExpired();
            return localFallback.size();
        }

        @Override
        public Set<K> keys() {
            purgeExpired();
            return Collections.unmodifiableSet(localFallback.keySet());
        }

        @Override
        public Collection<V> values() {
            purgeExpired();
            List<V> result = new java.util.ArrayList<>(localFallback.size());
            for (CacheEntry<V> entry : localFallback.values()) {
                result.add(entry.value);
            }
            return Collections.unmodifiableCollection(result);
        }

        private void purgeExpired() {
            localFallback.entrySet().removeIf(e -> e.getValue().isExpired());
        }

        private static String serializeAuthz(SimpleAuthorizationInfo info) throws Exception {
            Map<String, Object> map = new HashMap<>();
            map.put("roles", info.getRoles() == null ? Collections.emptyList() : info.getRoles());
            map.put("permissions", info.getStringPermissions() == null ? Collections.emptyList() : info.getStringPermissions());
            return OBJECT_MAPPER.writeValueAsString(map);
        }

        @SuppressWarnings("unchecked")
        private static SimpleAuthorizationInfo deserializeAuthz(String json) throws Exception {
            Map<String, Object> map = OBJECT_MAPPER.readValue(json, Map.class);
            SimpleAuthorizationInfo info = new SimpleAuthorizationInfo();
            Object roles = map.get("roles");
            if (roles instanceof List) {
                info.setRoles(new HashSet<>((List<String>) roles));
            }
            Object perms = map.get("permissions");
            if (perms instanceof List) {
                info.setStringPermissions(new HashSet<>((List<String>) perms));
            }
            return info;
        }
    }
}
