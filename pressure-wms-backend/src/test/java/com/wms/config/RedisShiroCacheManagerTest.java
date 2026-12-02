package com.wms.config;

import org.apache.shiro.authz.SimpleAuthorizationInfo;
import org.apache.shiro.cache.Cache;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedisShiroCacheManagerTest {

    @Test
    @SuppressWarnings("unchecked")
    void storesAndReadsAuthorizationInfoFromRedis() {
        Map<String, String> fakeRedis = new HashMap<>();
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(ops);
        doAnswer(inv -> {
            fakeRedis.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(ops).set(anyString(), anyString(), any(Duration.class));
        when(ops.get(anyString())).thenAnswer(inv -> fakeRedis.get(inv.getArgument(0)));
        when(redis.delete(anyString())).thenAnswer(inv -> fakeRedis.remove(inv.getArgument(0)) != null);

        RedisShiroCacheManager manager = new RedisShiroCacheManager(provider);
        Cache<String, SimpleAuthorizationInfo> cache = manager.getCache("wmsAuthorizationCache");

        SimpleAuthorizationInfo info = new SimpleAuthorizationInfo(Collections.singleton("admin"));
        info.addStringPermission("basic:material:list");

        cache.put("alice", info);
        // 清空本地缓存，验证从 Redis 反序列化读取
        cache.clear();
        SimpleAuthorizationInfo loaded = cache.get("alice");
        assertNotNull(loaded);
        assertTrue(loaded.getRoles().contains("admin"));
        assertTrue(loaded.getStringPermissions().contains("basic:material:list"));

        cache.remove("alice");
        assertNull(cache.get("alice"));
    }

    @Test
    void fallsBackToLocalMemoryWhenRedisUnavailable() {
        RedisShiroCacheManager manager = new RedisShiroCacheManager(null);
        Cache<String, SimpleAuthorizationInfo> cache = manager.getCache("wmsAuthorizationCache");

        SimpleAuthorizationInfo info = new SimpleAuthorizationInfo(Collections.singleton("purchaser"));
        cache.put("bob", info);

        SimpleAuthorizationInfo loaded = cache.get("bob");
        assertNotNull(loaded);
        assertTrue(loaded.getRoles().contains("purchaser"));
    }

    @Test
    void evictsExpiredLocalFallbackEntries() throws InterruptedException {
        RedisShiroCacheManager manager = new RedisShiroCacheManager(null, Duration.ofMillis(40));
        Cache<String, SimpleAuthorizationInfo> cache = manager.getCache("wmsAuthorizationCache");

        cache.put("carol", new SimpleAuthorizationInfo(Collections.singleton("employee")));
        assertNotNull(cache.get("carol"));

        Thread.sleep(70);
        assertNull(cache.get("carol"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void evictNamespaceClearsLocalAndRedisKeys() {
        Map<String, String> fakeRedis = new HashMap<>();
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(ops);
        doAnswer(inv -> {
            fakeRedis.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(ops).set(anyString(), anyString(), any(Duration.class));
        when(ops.get(anyString())).thenAnswer(inv -> fakeRedis.get(inv.getArgument(0)));
        when(redis.keys("wms:shiro:wmsAuthorizationCache:*")).thenAnswer(inv -> new java.util.HashSet<>(fakeRedis.keySet()));
        when(redis.delete(any(java.util.Collection.class))).thenAnswer(inv -> {
            java.util.Collection<String> keys = inv.getArgument(0);
            int count = 0;
            for (String k : keys) {
                if (fakeRedis.remove(k) != null) count++;
            }
            return (long) count;
        });

        RedisShiroCacheManager manager = new RedisShiroCacheManager(provider);
        Cache<String, SimpleAuthorizationInfo> cache = manager.getCache("wmsAuthorizationCache");
        cache.put("1", new SimpleAuthorizationInfo(Collections.singleton("admin")));
        cache.put("2", new SimpleAuthorizationInfo(Collections.singleton("employee")));

        manager.evictNamespace("wmsAuthorizationCache");

        assertNull(cache.get("1"));
        assertNull(cache.get("2"));
        assertTrue(fakeRedis.isEmpty());
    }
}
