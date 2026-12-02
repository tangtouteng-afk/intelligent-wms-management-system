package com.wms.service;

import com.wms.face.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.concurrent.Semaphore;

@Service
public class LivenessService {
    private final FaceEngine engine;
    private final FaceProperties config;
    private final FaceService faces;
    private final LivenessChallengeStore store;
    private final Semaphore inference = new Semaphore(2);

    public LivenessService(FaceEngine engine, FaceProperties config, FaceService faces) {
        this(engine, config, faces, new LivenessChallengeStore());
    }

    @Autowired
    public LivenessService(FaceEngine engine, FaceProperties config, FaceService faces, LivenessChallengeStore store) {
        this.engine = engine;
        this.config = config;
        this.faces = faces;
        this.store = store != null ? store : new LivenessChallengeStore();
    }

    public boolean ready() {
        return engine instanceof LocalOnnxFaceEngine && ((LocalOnnxFaceEngine) engine).livenessReady();
    }

    public int seconds() {
        return Math.max(10, Math.min(90, config.getChallengeSeconds()));
    }

    public synchronized Map<String, Object> begin(String session) {
        if (!ready()) throw new IllegalArgumentException("活体模型未就绪，请使用账号密码登录");
        int ttl = seconds();
        Challenge c = new Challenge(System.currentTimeMillis() + 1000L * ttl);
        store.saveNew(session, c, ttl);
        return c.progress("请自然看向摄像头");
    }

    @Scheduled(fixedDelay = 5000)
    public void expire() {
        store.expireLocal(System.currentTimeMillis());
    }

    // Intermediate replies carry a new one-use token. A terminal reply contains only
    // the authenticated frame's embedding, for use inside the controller.
    public Step advance(String session, String ticket, String image) {
        if (session == null || ticket == null) throw invalid();
        String nextTicket = UUID.randomUUID().toString();
        long nowMs = System.currentTimeMillis();
        Challenge c = store.claimAndRotateTicket(session, ticket, nextTicket, nowMs);
        if (c == null) throw invalid();

        synchronized (c) {
            if (!inference.tryAcquire()) {
                store.removeIfCurrent(session, nextTicket, c);
                throw new IllegalArgumentException("识别繁忙，请重新开始");
            }
            try {
                if (++c.frames > 120) throw invalid();
                if (image == null || image.length() > 200000) throw new IllegalArgumentException("活体帧过大或为空");
                byte[] bytes = faces.decodeImage(image);
                String fingerprint = fingerprint(bytes);
                long receivedAt = System.nanoTime();
                if (c.fingerprints.contains(fingerprint)) {
                    if (!store.updateIfCurrent(session, nextTicket, c, System.currentTimeMillis())) throw invalid();
                    return new Step(c.progress("请自然看向摄像头"), null);
                }
                BufferedImage picture = readFrame(bytes);
                LiveFrame frame = ((LocalOnnxFaceEngine) engine).observe(picture);
                boolean complete = c.accept(frame, fingerprint, receivedAt, engine, config);
                if (complete) {
                    if (c.expires <= System.currentTimeMillis() || !store.removeIfCurrent(session, nextTicket, c)) {
                        throw invalid();
                    }
                    return new Step(null, c.best.feature);
                }
                if (!store.updateIfCurrent(session, nextTicket, c, System.currentTimeMillis())) {
                    throw invalid();
                }
                return new Step(c.progress("正在验证，请自然看向摄像头"), null);
            } catch (FaceCaptureException e) {
                // Any interruption restarts the sequence; do not combine separated faces.
                c.reset();
                if (!store.updateIfCurrent(session, nextTicket, c, System.currentTimeMillis())) {
                    throw invalid();
                }
                return new Step(c.progress(e.getMessage()), null);
            } catch (RuntimeException e) {
                store.removeIfCurrent(session, nextTicket, c);
                throw e;
            } finally {
                inference.release();
            }
        }
    }

    static BufferedImage readFrame(byte[] bytes) {
        try (MemoryCacheImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(bytes))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IllegalArgumentException("无效的摄像头画面");
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                if (!"JPEG".equalsIgnoreCase(reader.getFormatName()) ||
                        reader.getWidth(0) > 640 || reader.getHeight(0) > 640) {
                    throw new IllegalArgumentException("请使用不超过 640 像素的 JPEG 画面");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw new IllegalArgumentException("无法读取摄像头画面", e);
        }
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("验证已失效，请重新开始");
    }

    public static final class Step {
        public final Map<String, Object> progress;
        public final float[] feature;

        Step(Map<String, Object> progress, float[] feature) {
            this.progress = progress;
            this.feature = feature;
        }
    }

    private static String fingerprint(byte[] frame) {
        try {
            return Base64.getEncoder().encodeToString(MessageDigest.getInstance("SHA-256").digest(frame));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    static final class Challenge {
        final long expires;
        final Set<String> fingerprints = new HashSet<>();
        String ticket = UUID.randomUUID().toString();
        float[] reference;
        LiveFrame best;
        long firstFrame;
        long lastFrame;
        double sum;
        int frames;

        Challenge(long expires) {
            this.expires = expires;
        }

        void reset() {
            fingerprints.clear();
            reference = null;
            best = null;
            sum = 0;
        }

        Map<String, Object> progress(String hint) {
            Map<String, Object> out = new LinkedHashMap<>();
            out.put("challengeId", ticket);
            out.put("instruction", hint);
            return out;
        }

        boolean accept(LiveFrame frame, String fingerprint, long receivedAt, FaceEngine engine, FaceProperties config) {
            if (reference != null && receivedAt - lastFrame > 2_500_000_000L) reset();
            if (reference == null) {
                reference = frame.feature;
                firstFrame = receivedAt;
            } else if (!(engine.similarity(reference, frame.feature) >= Math.max(0.55, config.getSimilarityThreshold()))) {
                throw new IllegalArgumentException("画面中的人脸发生变化，请重新识别");
            }
            double threshold = config.getPassiveThreshold();
            if (!Double.isFinite(threshold) || threshold < 0.6 || threshold > 1
                    || !Double.isFinite(frame.score) || frame.score < threshold - 0.15) {
                throw new IllegalArgumentException("无法确认真人，请调整光线后重新识别，或使用账号密码登录");
            }
            if (!fingerprints.add(fingerprint)) return false;
            lastFrame = receivedAt;
            sum += frame.score;
            if (best == null || frame.quality > best.quality) best = frame;
            int count = fingerprints.size();
            if (count < Math.max(3, config.getPassiveMinFrames())
                    || receivedAt - firstFrame < Math.max(1000L, config.getPassiveWindowMs()) * 1_000_000L) {
                return false;
            }
            if (sum / count < threshold) {
                throw new IllegalArgumentException("无法确认真人，请重新识别或使用账号密码登录");
            }
            return true;
        }
    }
}
