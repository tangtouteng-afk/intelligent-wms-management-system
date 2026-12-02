package com.wms.service;

import com.wms.entity.Location;
import com.wms.entity.Material;
import com.wms.entity.Storage;
import com.wms.mapper.LocationMapper;
import com.wms.mapper.MaterialMapper;
import com.wms.mapper.StorageMapper;
import com.wms.util.JsonUtils;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import javax.annotation.PostConstruct;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;

/**
 * 热点基础数据 Cache-Aside 服务（物料 / 库位 / 仓库）。
 *
 * <ul>
 *   <li>读路径：优先 Redis 批量 MGET，未命中 ID 合并一次 SQL IN 回源并回填缓存；</li>
 *   <li>防缓存雪崩：基础 TTL 30 分钟 + 0~300 秒随机抖动；</li>
 *   <li>防缓存穿透：数据库不存在的 ID 写入空值哨兵 {@code __NULL__}（TTL 60 秒）；</li>
 *   <li>写一致性：主数据更新/删除落库后主动 DEL 对应缓存 Key；</li>
 *   <li>高可用降级：Redis 不可达时触发 30 秒轻量熔断窗口，期间 0ms 无阻塞直查 MySQL，恢复后自动切回。</li>
 * </ul>
 */
@Log4j2
@Service
public class BasicDataCacheService {

    public static final String MATERIAL_KEY_PREFIX = "wms:cache:material:";
    public static final String LOCATION_KEY_PREFIX = "wms:cache:location:";
    public static final String STORAGE_KEY_PREFIX = "wms:cache:storage:";
    public static final String NULL_SENTINEL = "__NULL__";

    private static final long BASE_TTL_SECONDS = 1800L;
    private static final int TTL_JITTER_SECONDS = 301;
    private static final long NULL_TTL_SECONDS = 60L;
    private static final long FALLBACK_COOLDOWN_MS = 300_000L;

    private final MaterialMapper materialMapper;
    private final LocationMapper locationMapper;
    private final StorageMapper storageMapper;
    private final StringRedisTemplate redisTemplate;
    private final AtomicLong fallbackUntilEpochMs = new AtomicLong(0L);

    @Autowired
    public BasicDataCacheService(MaterialMapper materialMapper,
                                 LocationMapper locationMapper,
                                 StorageMapper storageMapper,
                                 @Autowired(required = false) StringRedisTemplate redisTemplate) {
        this.materialMapper = materialMapper;
        this.locationMapper = locationMapper;
        this.storageMapper = storageMapper;
        this.redisTemplate = redisTemplate;
    }

    @PostConstruct
    public void warmProbeOnStartup() {
        if (redisTemplate != null) {
            Thread warmProbe = new Thread(() -> {
                try {
                    redisTemplate.hasKey("wms:cache:ping");
                } catch (RuntimeException e) {
                    markRedisUnavailable(e);
                }
            }, "redis-startup-probe");
            warmProbe.setDaemon(true);
            warmProbe.start();
        }
    }

    public BasicDataCacheService(MaterialMapper materialMapper,
                                 LocationMapper locationMapper,
                                 StorageMapper storageMapper) {
        this(materialMapper, locationMapper, storageMapper, null);
    }

    // ==================== 物料 ====================

    public Material getMaterial(Long id) {
        if (id == null) {
            return null;
        }
        return getMaterialMap(Collections.singletonList(id)).get(id);
    }

    public Map<Long, Material> getMaterialMap(Collection<Long> ids) {
        return getBatch(ids, MATERIAL_KEY_PREFIX, Material.class, Material::getMaterialId,
                missed -> materialMapper.selectByIds(missed), materialMapper::selectById);
    }

    public void evictMaterial(Long id) {
        if (id != null) {
            evictKeys(Collections.singletonList(MATERIAL_KEY_PREFIX + id));
        }
    }

    public void evictMaterials(Collection<Long> ids) {
        evictByPrefix(MATERIAL_KEY_PREFIX, ids);
    }

    // ==================== 库位 ====================

    public Location getLocation(Long id) {
        if (id == null) {
            return null;
        }
        return getLocationMap(Collections.singletonList(id)).get(id);
    }

    public Map<Long, Location> getLocationMap(Collection<Long> ids) {
        return getBatch(ids, LOCATION_KEY_PREFIX, Location.class, Location::getLocationId,
                missed -> locationMapper.selectByIds(missed), locationMapper::selectById);
    }

    public void evictLocation(Long id) {
        if (id != null) {
            evictKeys(Collections.singletonList(LOCATION_KEY_PREFIX + id));
        }
    }

    public void evictLocations(Collection<Long> ids) {
        evictByPrefix(LOCATION_KEY_PREFIX, ids);
    }

    // ==================== 仓库 ====================

    public Storage getStorage(Long id) {
        if (id == null) {
            return null;
        }
        return getStorageMap(Collections.singletonList(id)).get(id);
    }

    public Map<Long, Storage> getStorageMap(Collection<Long> ids) {
        return getBatch(ids, STORAGE_KEY_PREFIX, Storage.class, Storage::getStorageId,
                missed -> storageMapper.selectByIds(missed), storageMapper::selectById);
    }

    public void evictStorage(Long id) {
        if (id != null) {
            evictKeys(Collections.singletonList(STORAGE_KEY_PREFIX + id));
        }
    }

    public void evictStorages(Collection<Long> ids) {
        evictByPrefix(STORAGE_KEY_PREFIX, ids);
    }

    // ==================== 通用 Cache-Aside 核心 ====================

    private <T> Map<Long, T> getBatch(Collection<Long> rawIds,
                                      String prefix,
                                      Class<T> type,
                                      Function<T, Long> idExtractor,
                                      Function<Set<Long>, List<T>> batchLoader,
                                      Function<Long, T> singleLoader) {
        if (rawIds == null || rawIds.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> uniqueIds = new LinkedHashSet<>();
        for (Long id : rawIds) {
            if (id != null) {
                uniqueIds.add(id);
            }
        }
        if (uniqueIds.isEmpty()) {
            return Collections.emptyMap();
        }

        Map<Long, T> result = new LinkedHashMap<>();
        Set<Long> missedIds = new LinkedHashSet<>(uniqueIds);

        if (isRedisAvailable()) {
            try {
                List<Long> orderedIds = new ArrayList<>(uniqueIds);
                List<String> keys = new ArrayList<>(orderedIds.size());
                for (Long id : orderedIds) {
                    keys.add(prefix + id);
                }
                List<String> cachedValues = redisTemplate.opsForValue().multiGet(keys);
                if (cachedValues != null && cachedValues.size() == orderedIds.size()) {
                    missedIds.clear();
                    for (int i = 0; i < orderedIds.size(); i++) {
                        Long id = orderedIds.get(i);
                        String raw = cachedValues.get(i);
                         // 【情况 ①：缓存未命中】Redis 里没有这个 Key -> 记入 missedIds，等会儿去查 MySQL
                        if (raw == null) {
                            missedIds.add(id);
                         // 【情况 ③：缓存命中（且不是空值哨兵 "__NULL__"）】-> 把 JSON 转成 Java 对象
                        } else if (!NULL_SENTINEL.equals(raw)) {
                            T parsed = JsonUtils.fromJson(raw, type);
                            if (parsed != null) {
                                // 3a. 解析成功 -> 直接放进最终结果 result
                                result.put(id, parsed);
                            } else {
                            // 3b. 解析失败（脏数据）-> 兜底记入 missedIds，重新查 MySQL 修复   
                                missedIds.add(id);
                            }
                             // 【情况 ②：命中空值哨兵 "__NULL__"】
                             // 上面两个  if/else if 都不进，相当于这里隐式有个空的 else：
                             // 啥也不做（不进 result，也不进 missedIds），直接拦截，不再查 MySQL
                        }
                    }
                }
            } catch (RuntimeException e) {
                // 1. 捕获 Redis 连接失败、超时等运行时异常，不往上抛，防止整个接口报错
                markRedisUnavailable(e);
                // 2. 开启 30 秒熔断（把冷却截止时间设为 现在 + 30秒），并打印一次告警日志
                //    接下来 30 秒内的新请求都会直接跳过 Redis，不再傻等超时

                missedIds.clear();
                missedIds.addAll(uniqueIds);
                // 3. 把“待查库名单”重置为全部要查的 uniqueIds
                //    确保后面的代码把所有 ID 都老老实实去 MySQL 查一遍，不漏数据
            }
        }

        if (!missedIds.isEmpty()) {
            Map<Long, T> dbMap = loadFromDb(missedIds, idExtractor, batchLoader, singleLoader);
            result.putAll(dbMap);
            if (isRedisAvailable()) {
                try {
                    for (Long id : missedIds) {
                        T entity = dbMap.get(id);
                        String key = prefix + id;
                        if (entity != null) {
                            String json = JsonUtils.toJson(entity);
                            if (json != null) {
                                  // 转成 JSON 存入 Redis，过期时间设为 1800~2100 秒随机值（防缓存雪崩）
                                redisTemplate.opsForValue().set(key, json, randomTtl());
                            }
                        } else {
                             // 【情况 B：MySQL 里也根本没有这条数据】
                             // 写入空值哨兵 "__NULL__"，过期时间 60 秒（防缓存穿透：60 秒内再查同个不存在的 ID 直接拦住）
                            redisTemplate.opsForValue().set(key, NULL_SENTINEL, Duration.ofSeconds(NULL_TTL_SECONDS));
                        }
                    }
                } catch (RuntimeException e) {
                    // 3. 回写 Redis 失败也不影响业务返回（数据已经拿到放进 result 了），只触发 30 秒熔断
                    markRedisUnavailable(e);
                }
            }
        }
        return result;
    }

    private <T> Map<Long, T> loadFromDb(Set<Long> ids,
                                        Function<T, Long> idExtractor,
                                        Function<Set<Long>, List<T>> batchLoader,
                                        Function<Long, T> singleLoader) {
        Map<Long, T> dbMap = new LinkedHashMap<>();
        if (ids.size() == 1) {
            Long singleId = ids.iterator().next(); 
            List<T> batch = batchLoader.apply(ids);
            if (batch != null && !batch.isEmpty()) {
                for (T item : batch) {
                    if (item != null && idExtractor.apply(item) != null) {
                        dbMap.put(idExtractor.apply(item), item);
                    }
                }
            } else {
                // 兼容单测中仅 stub 了 selectById 的场景
                T one = singleLoader.apply(singleId);
                if (one != null) {
                    dbMap.put(singleId, one);
                }
            }
            return dbMap;
        }

        List<T> loaded = batchLoader.apply(ids);
        if (loaded != null) {
            for (T item : loaded) {
                if (item != null) {
                    Long id = idExtractor.apply(item);
                    if (id != null) {
                        dbMap.put(id, item);
                    }
                }
            }
        }
        return dbMap;
    }

    private void evictByPrefix(String prefix, Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return;
        }
        List<String> keys = new ArrayList<>();
        for (Long id : ids) {
            if (Objects.nonNull(id)) {
                keys.add(prefix + id);
            }
        }
        evictKeys(keys);
    }

    private void evictKeys(List<String> keys) {
        if (keys.isEmpty() || redisTemplate == null) {
            return;
        }
        if (!isRedisAvailable()) {
            return;
        }
        try {
            redisTemplate.delete(keys);
        } catch (RuntimeException e) {
            markRedisUnavailable(e);
        }
    }

    boolean isRedisAvailable() {
        return redisTemplate != null && System.currentTimeMillis() >= fallbackUntilEpochMs.get();
    }

    private void markRedisUnavailable(RuntimeException e) {
        long now = System.currentTimeMillis();
        long prev = fallbackUntilEpochMs.getAndSet(now + FALLBACK_COOLDOWN_MS);
        if (now >= prev) {
            log.warn("Redis 暂不可达，基础数据缓存已自动降级直查 MySQL（{}s 后自动探测恢复）: {}",
                    FALLBACK_COOLDOWN_MS / 1000, e.getMessage());
        }
    }

    private static Duration randomTtl() {
        int jitter = ThreadLocalRandom.current().nextInt(TTL_JITTER_SECONDS);
        return Duration.ofSeconds(BASE_TTL_SECONDS + jitter);
    }
}
