package com.wms.service;

import com.wms.dto.MaterialRequest;
import com.wms.entity.Material;
import com.wms.face.FaceProperties;
import com.wms.face.LiveFrame;
import com.wms.face.LocalOnnxFaceEngine;
import com.wms.mapper.LocationMapper;
import com.wms.mapper.MaterialMapper;
import com.wms.mapper.StorageMapper;
import com.wms.service.impl.MaterialServiceImpl;
import com.wms.util.JsonUtils;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class RedisIntegrationUnitTest {

    @Test
    @SuppressWarnings("unchecked")
    void livenessChallengeStoreUsesRedisLuaScriptsAndTtl() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);

        LivenessChallengeStore store = new LivenessChallengeStore(redis);
        LivenessService.Challenge challenge = new LivenessService.Challenge(System.currentTimeMillis() + 30_000L);
        String originalTicket = challenge.ticket;

        // 1. saveNew 写入带 TTL 的 Challenge JSON
        store.saveNew("sid-1", challenge, 30);
        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOps).set(eq("wms:face:challenge:sid-1"), jsonCaptor.capture(), eq(Duration.ofSeconds(30)));

        // 模拟 Lua 脚本原子轮换 ticket 后返回的 JSON
        LivenessChallengeStore.Snapshot snap = JsonUtils.fromJson(jsonCaptor.getValue(), LivenessChallengeStore.Snapshot.class);
        assertNotNull(snap);
        assertEquals(originalTicket, snap.getTicket());
        snap.setTicket("rotated-ticket");
        when(redis.execute(eq(LivenessChallengeStore.CLAIM_TICKET_SCRIPT),
                eq(Collections.singletonList("wms:face:challenge:sid-1")),
                eq(originalTicket), eq("rotated-ticket"), anyString()))
                .thenReturn(JsonUtils.toJson(snap));

        // 2. claimAndRotateTicket 走 Lua 原子消费
        LivenessService.Challenge claimed = store.claimAndRotateTicket("sid-1", originalTicket, "rotated-ticket", System.currentTimeMillis());
        assertNotNull(claimed);
        assertEquals("rotated-ticket", claimed.ticket);

        // 3. updateIfCurrent & removeIfCurrent 走 Lua CAS 脚本
        when(redis.execute(eq(LivenessChallengeStore.CAS_UPDATE_SCRIPT),
                eq(Collections.singletonList("wms:face:challenge:sid-1")),
                eq("rotated-ticket"), anyString(), anyString()))
                .thenReturn(1L);
        assertTrue(store.updateIfCurrent("sid-1", "rotated-ticket", claimed, System.currentTimeMillis()));

        when(redis.execute(eq(LivenessChallengeStore.CAS_DELETE_SCRIPT),
                eq(Collections.singletonList("wms:face:challenge:sid-1")),
                eq("rotated-ticket")))
                .thenReturn(1L);
        assertTrue(store.removeIfCurrent("sid-1", "rotated-ticket", claimed));
    }

    @Test
    void livenessServiceDegradesToLocalMemoryWhenRedisUnreachable() throws Exception {
        StringRedisTemplate brokenRedis = mock(StringRedisTemplate.class);
        when(brokenRedis.opsForValue()).thenThrow(new RedisConnectionFailureException("Connection refused"));

        LocalOnnxFaceEngine engine = mock(LocalOnnxFaceEngine.class);
        when(engine.livenessReady()).thenReturn(true);
        when(engine.similarity(any(), any())).thenCallRealMethod();
        when(engine.observe(any())).thenReturn(new LiveFrame(new float[]{1f, 0f}, 0.98, 0.9));

        FaceService faces = mock(FaceService.class);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB), "jpg", out);
        when(faces.decodeImage("frame")).thenReturn(out.toByteArray());

        LivenessService service = new LivenessService(engine, new FaceProperties(), faces, new LivenessChallengeStore(brokenRedis));
        Map<String, Object> begin = service.begin("local-fallback-sid");
        String ticket = begin.get("challengeId").toString();

        LivenessService.Step step = service.advance("local-fallback-sid", ticket, "frame");
        assertNotNull(step.progress);
        // 旧一次性 ticket 重放仍被严格拦截
        assertThrows(IllegalArgumentException.class, () -> service.advance("local-fallback-sid", ticket, "frame"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void basicDataCacheUsesMgetNullSentinelJitterTtlAndWriteEviction() {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        when(redis.opsForValue()).thenReturn(valueOps);

        MaterialMapper materialMapper = mock(MaterialMapper.class);
        LocationMapper locationMapper = mock(LocationMapper.class);
        StorageMapper storageMapper = mock(StorageMapper.class);

        Material cachedMat = new Material();
        cachedMat.setMaterialId(1L);
        cachedMat.setMaterialCode("M-001");
        cachedMat.setMaterialName("弹簧管");

        Material dbMat = new Material();
        dbMat.setMaterialId(2L);
        dbMat.setMaterialCode("M-002");
        dbMat.setMaterialName("表盘");

        // ID=1 命中缓存，ID=2 未命中，ID=3 命中防穿透空值哨兵，ID=4 未命中且 DB 不存在
        List<String> keys = Arrays.asList(
                "wms:cache:material:1",
                "wms:cache:material:2",
                "wms:cache:material:3",
                "wms:cache:material:4"
        );
        when(valueOps.multiGet(keys)).thenReturn(Arrays.asList(
                JsonUtils.toJson(cachedMat),
                null,
                BasicDataCacheService.NULL_SENTINEL,
                null
        ));
        when(materialMapper.selectByIds(anyCollection())).thenReturn(Collections.singletonList(dbMat));

        BasicDataCacheService cacheService = new BasicDataCacheService(materialMapper, locationMapper, storageMapper, redis);
        Map<Long, Material> map = cacheService.getMaterialMap(Arrays.asList(1L, 2L, 3L, 4L));

        assertEquals(2, map.size());
        assertEquals("弹簧管", map.get(1L).getMaterialName());
        assertEquals("表盘", map.get(2L).getMaterialName());
        assertFalse(map.containsKey(3L));
        assertFalse(map.containsKey(4L));

        // 验证未命中且存在的 ID=2 写入随机防雪崩 TTL（1800~2100s）
        ArgumentCaptor<Duration> ttlCaptor = ArgumentCaptor.forClass(Duration.class);
        verify(valueOps).set(eq("wms:cache:material:2"), anyString(), ttlCaptor.capture());
        long ttlSeconds = ttlCaptor.getValue().getSeconds();
        assertTrue(ttlSeconds >= 1800 && ttlSeconds <= 2100);

        // 验证未命中且 DB 不存在的 ID=4 写入空值哨兵防穿透（60s）
        verify(valueOps).set(eq("wms:cache:material:4"), eq(BasicDataCacheService.NULL_SENTINEL), eq(Duration.ofSeconds(60)));

        // 验证 MaterialServiceImpl 更新主数据后主动驱逐缓存 Key
        when(materialMapper.selectById(2L)).thenReturn(dbMat);
        when(materialMapper.update(any())).thenReturn(1);
        MaterialServiceImpl materialService = new MaterialServiceImpl(materialMapper, cacheService);
        MaterialRequest updateReq = new MaterialRequest();
        updateReq.setMaterialId(2L);
        updateReq.setMaterialCode("M-002");
        updateReq.setMaterialName("高精度表盘");
        assertTrue(materialService.update(updateReq));
        verify(redis).delete(Collections.singletonList("wms:cache:material:2"));
    }
}
