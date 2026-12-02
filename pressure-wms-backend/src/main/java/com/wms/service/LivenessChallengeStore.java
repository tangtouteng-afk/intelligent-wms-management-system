package com.wms.service;

import com.wms.face.LiveFrame;
import com.wms.util.JsonUtils;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 刷脸活体多帧 Challenge 状态存储：
 * <ul>
 *   <li>优先使用 Redis + Lua 脚本实现跨实例共享与一次性 Ticket 原子防重放（兼容 Redis 2.6+ 的 PTTL/PSETEX）；</li>
 *   <li>Redis 不可用时自动触发 30 秒轻量熔断并回退到本地 ConcurrentHashMap，保障单机无 Redis 环境零配置可用。</li>
 * </ul>
 */
@Log4j2
@Component
public class LivenessChallengeStore {

    public static final String KEY_PREFIX = "wms:face:challenge:";
    private static final int MAX_LOCAL_SESSIONS = 256;
    private static final long FALLBACK_COOLDOWN_MS = 30_000L;

    /**
     * Lua 原子消费并轮换一次性 Ticket：
     * KEYS[1] = challenge key
     * ARGV[1] = 客户端提交的 expectedTicket
     * ARGV[2] = 轮换后的 newTicket
     * ARGV[3] = 当前毫秒时间戳
     * 返回：轮换更新后的 JSON；若不存在、已过期或 ticket 不匹配（重放/并发抢占）返回 nil。
     */
    static final DefaultRedisScript<String> CLAIM_TICKET_SCRIPT;

    /**
     * Lua 原子条件写回（仅当存储中的 ticket 仍为本次 advance 持有的 claimedTicket 时才更新，防止覆盖新发起的 begin 会话）：
     * KEYS[1] = challenge key
     * ARGV[1] = claimedTicket
     * ARGV[2] = 新状态 JSON
     * ARGV[3] = 当前毫秒时间戳
     * 返回：1=成功，0=已被替换或已过期
     */
    static final DefaultRedisScript<Long> CAS_UPDATE_SCRIPT;

    /**
     * Lua 原子条件删除（仅当存储中的 ticket 仍为本次持有的 claimedTicket 时删除）：
     * KEYS[1] = challenge key
     * ARGV[1] = claimedTicket
     * 返回：1=删除成功，0=已被替换或不存在
     */
    static final DefaultRedisScript<Long> CAS_DELETE_SCRIPT;

    static {
        CLAIM_TICKET_SCRIPT = new DefaultRedisScript<>();
        CLAIM_TICKET_SCRIPT.setResultType(String.class);
        CLAIM_TICKET_SCRIPT.setScriptText(
                "local raw = redis.call('GET', KEYS[1])\n"
                + "if not raw then return nil end\n"
                + "local pttl = redis.call('PTTL', KEYS[1])\n"
                + "if pttl <= 0 then redis.call('DEL', KEYS[1]); return nil end\n"
                + "local state = cjson.decode(raw)\n"
                + "if state['ticket'] ~= ARGV[1] then return nil end\n"
                + "if tonumber(state['expires']) <= tonumber(ARGV[3]) then redis.call('DEL', KEYS[1]); return nil end\n"
                + "state['ticket'] = ARGV[2]\n"
                + "local updated = cjson.encode(state)\n"
                + "redis.call('PSETEX', KEYS[1], pttl, updated)\n"
                + "return updated"
        );

        CAS_UPDATE_SCRIPT = new DefaultRedisScript<>();
        CAS_UPDATE_SCRIPT.setResultType(Long.class);
        CAS_UPDATE_SCRIPT.setScriptText(
                "local raw = redis.call('GET', KEYS[1])\n"
                + "if not raw then return 0 end\n"
                + "local pttl = redis.call('PTTL', KEYS[1])\n"
                + "if pttl <= 0 then redis.call('DEL', KEYS[1]); return 0 end\n"
                + "local state = cjson.decode(raw)\n"
                + "if state['ticket'] ~= ARGV[1] then return 0 end\n"
                + "if tonumber(state['expires']) <= tonumber(ARGV[3]) then redis.call('DEL', KEYS[1]); return 0 end\n"
                + "redis.call('PSETEX', KEYS[1], pttl, ARGV[2])\n"
                + "return 1"
        );

        CAS_DELETE_SCRIPT = new DefaultRedisScript<>();
        CAS_DELETE_SCRIPT.setResultType(Long.class);
        CAS_DELETE_SCRIPT.setScriptText(
                "local raw = redis.call('GET', KEYS[1])\n"
                + "if not raw then return 0 end\n"
                + "local state = cjson.decode(raw)\n"
                + "if state['ticket'] ~= ARGV[1] then return 0 end\n"
                + "return redis.call('DEL', KEYS[1])"
        );
    }

    private final StringRedisTemplate redisTemplate;
    private final ConcurrentHashMap<String, LivenessService.Challenge> localActive = new ConcurrentHashMap<>();
    private final AtomicLong fallbackUntilEpochMs = new AtomicLong(0L);

    @Autowired
    public LivenessChallengeStore(@Autowired(required = false) StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public LivenessChallengeStore() {
        this(null);
    }

    public void saveNew(String session, LivenessService.Challenge challenge, int ttlSeconds) {
        if (isRedisAvailable()) {
            try {
                String json = JsonUtils.toJson(Snapshot.from(challenge));
                redisTemplate.opsForValue().set(KEY_PREFIX + session, json, Duration.ofSeconds(ttlSeconds));
                localActive.remove(session);
                return;
            } catch (RuntimeException e) {
                markRedisUnavailable(e);
            }
        }
        synchronized (localActive) {
            if (localActive.size() >= MAX_LOCAL_SESSIONS && !localActive.containsKey(session)) {
                throw new IllegalArgumentException("验证繁忙，请稍后重试");
            }
            localActive.put(session, challenge);
        }
    }

    /**
     * 原子验证 expectedTicket 并轮换为 newTicket。返回持有状态快照，失败返回 null。
     */
    public LivenessService.Challenge claimAndRotateTicket(String session, String expectedTicket, String newTicket, long nowMs) {
        if (expectedTicket == null || session == null) {
            return null;
        }
        if (isRedisAvailable() && !localActive.containsKey(session)) {
            try {
                String updatedJson = redisTemplate.execute(
                        CLAIM_TICKET_SCRIPT,
                        Collections.singletonList(KEY_PREFIX + session),
                        expectedTicket,
                        newTicket,
                        String.valueOf(nowMs)
                );
                if (updatedJson == null) {
                    return null;
                }
                Snapshot snapshot = JsonUtils.fromJson(updatedJson, Snapshot.class);
                return snapshot == null ? null : snapshot.toChallenge();
            } catch (RuntimeException e) {
                markRedisUnavailable(e);
            }
        }

        LivenessService.Challenge c = localActive.get(session);
        if (c == null) {
            return null;
        }
        synchronized (c) {
            if (!expectedTicket.equals(c.ticket) || c.expires <= nowMs || localActive.get(session) != c) {
                return null;
            }
            c.ticket = newTicket;
            return c;
        }
    }

    /**
     * 原子更新进行中的 Challenge（要求当前 ticket 仍匹配 claimedTicket）。
     */
    public boolean updateIfCurrent(String session, String claimedTicket, LivenessService.Challenge challenge, long nowMs) {
        if (challenge.expires <= nowMs) {
            removeIfCurrent(session, claimedTicket, challenge);
            return false;
        }
        if (isRedisAvailable() && !localActive.containsKey(session)) {
            try {
                String json = JsonUtils.toJson(Snapshot.from(challenge));
                Long ok = redisTemplate.execute(
                        CAS_UPDATE_SCRIPT,
                        Collections.singletonList(KEY_PREFIX + session),
                        claimedTicket,
                        json,
                        String.valueOf(nowMs)
                );
                return ok != null && ok == 1L;
            } catch (RuntimeException e) {
                markRedisUnavailable(e);
                return false;
            }
        }
        return localActive.get(session) == challenge && claimedTicket.equals(challenge.ticket);
    }

    /**
     * 原子完成/作废并移除当前 Challenge（要求当前 ticket 仍匹配 claimedTicket）。
     */
    public boolean removeIfCurrent(String session, String claimedTicket, LivenessService.Challenge challenge) {
        if (isRedisAvailable() && !localActive.containsKey(session)) {
            try {
                Long removed = redisTemplate.execute(
                        CAS_DELETE_SCRIPT,
                        Collections.singletonList(KEY_PREFIX + session),
                        claimedTicket
                );
                return removed != null && removed > 0L;
            } catch (RuntimeException e) {
                markRedisUnavailable(e);
                return false;
            }
        }
        return localActive.remove(session, challenge);
    }

    public void expireLocal(long nowMs) {
        localActive.entrySet().removeIf(e -> e.getValue().expires <= nowMs);
    }

    boolean isRedisAvailable() {
        return redisTemplate != null && System.currentTimeMillis() >= fallbackUntilEpochMs.get();
    }

    private void markRedisUnavailable(RuntimeException e) {
        long now = System.currentTimeMillis();
        long prev = fallbackUntilEpochMs.getAndSet(now + FALLBACK_COOLDOWN_MS);
        if (now >= prev) {
            log.warn("Redis 暂不可达，刷脸活体 Challenge 已自动降级至本地内存存储（{}s 后自动探测恢复）: {}",
                    FALLBACK_COOLDOWN_MS / 1000, e.getMessage());
        }
    }

    @Data
    @NoArgsConstructor
    public static class Snapshot {
        private long expires;
        private Set<String> fingerprints = new HashSet<>();
        private String ticket;
        private float[] reference;
        private float[] bestFeature;
        private double bestScore;
        private double bestQuality;
        private boolean hasBest;
        private long firstFrame;
        private long lastFrame;
        private double sum;
        private int frames;

        static Snapshot from(LivenessService.Challenge c) {
            Snapshot s = new Snapshot();
            s.setExpires(c.expires);
            s.setFingerprints(new HashSet<>(c.fingerprints));
            s.setTicket(c.ticket);
            s.setReference(c.reference == null ? null : Arrays.copyOf(c.reference, c.reference.length));
            if (c.best != null) {
                s.setHasBest(true);
                s.setBestFeature(c.best.feature == null ? null : Arrays.copyOf(c.best.feature, c.best.feature.length));
                s.setBestScore(c.best.score);
                s.setBestQuality(c.best.quality);
            }
            s.setFirstFrame(c.firstFrame);
            s.setLastFrame(c.lastFrame);
            s.setSum(c.sum);
            s.setFrames(c.frames);
            return s;
        }

        LivenessService.Challenge toChallenge() {
            LivenessService.Challenge c = new LivenessService.Challenge(expires);
            if (fingerprints != null) {
                c.fingerprints.addAll(fingerprints);
            }
            c.ticket = ticket;
            c.reference = reference;
            if (hasBest && bestFeature != null) {
                c.best = new LiveFrame(bestFeature, bestScore, bestQuality);
            }
            c.firstFrame = firstFrame;
            c.lastFrame = lastFrame;
            c.sum = sum;
            c.frames = frames;
            return c;
        }
    }
}
