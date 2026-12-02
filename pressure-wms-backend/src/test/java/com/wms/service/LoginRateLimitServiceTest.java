package com.wms.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class LoginRateLimitServiceTest {

    @Test
    void localFallbackLocksAfterMaxAttemptsAndClearsOnSuccess() {
        LoginRateLimitService service = new LoginRateLimitService(null, 3, 60);

        assertEquals(0L, service.getRemainingLockSeconds("alice"));
        assertEquals(1, service.recordFailure("alice"));
        assertEquals(2, service.recordFailure("Alice"));
        assertEquals(0L, service.getRemainingLockSeconds("alice"));
        assertEquals(3, service.recordFailure("ALICE"));

        long remain = service.getRemainingLockSeconds("alice");
        assertTrue(remain > 0 && remain <= 60);

        service.clearFailures("alice");
        assertEquals(0L, service.getRemainingLockSeconds("alice"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisModeIncrementsSetsTtlAndFallsBackOnError() {
        ObjectProvider<StringRedisTemplate> provider = mock(ObjectProvider.class);
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(provider.getIfAvailable()).thenReturn(redis);
        when(redis.opsForValue()).thenReturn(ops);
        when(ops.increment("wms:auth:login-fail:bob")).thenReturn(1L);
        when(ops.get("wms:auth:login-fail:bob")).thenReturn("3");
        when(redis.getExpire("wms:auth:login-fail:bob")).thenReturn(120L);

        LoginRateLimitService service = new LoginRateLimitService(provider, 3, 300);

        assertEquals(1, service.recordFailure("bob"));
        verify(redis).expire(eq("wms:auth:login-fail:bob"), eq(Duration.ofSeconds(300)));
        assertEquals(120L, service.getRemainingLockSeconds("bob"));

        // 模拟 Redis 异常，验证平滑降级到本地内存
        when(ops.increment(anyString())).thenThrow(new RuntimeException("redis down"));
        when(ops.get(anyString())).thenThrow(new RuntimeException("redis down"));
        assertEquals(1, service.recordFailure("charlie"));
        assertEquals(0L, service.getRemainingLockSeconds("charlie"));

        service.clearFailures("bob");
        verify(redis).delete(any(String.class));
    }
}
