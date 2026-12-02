package com.wms.service;

import com.wms.entity.FaceFeature;
import com.wms.face.FaceEngine;
import com.wms.face.FaceProperties;
import com.wms.mapper.FaceFeatureMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 阶段2 任务1：人脸注册、特征提取入库、比对登录与信息管理。
 *
 * <p>隐私：图片只在内存中解码，提取完向量立即丢弃；数据库不存原图；
 * 对外返回的记录不含 feature 字段；除 1:N 登录外所有查询都强制带 user_id。</p>
 */
@Log4j2
@Service
@RequiredArgsConstructor
public class FaceService {

    private final FaceFeatureMapper faceMapper;
    private final FaceEngine faceEngine;
    private final FaceProperties props;

    /** 解码 base64 / data URL 图片，并做大小限制；原图不落盘、不写日志 */
    public byte[] decodeImage(String image) {
        if (image == null || image.trim().isEmpty()) {
            throw new IllegalArgumentException("图片不能为空");
        }
        String raw = image;
        int comma = raw.indexOf(',');
        if (raw.startsWith("data:") && comma > 0) {
            raw = raw.substring(comma + 1);
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(raw.replaceAll("\\s", ""));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("图片格式错误：必须是 base64 编码");
        }
        if (bytes.length == 0) {
            throw new IllegalArgumentException("图片为空");
        }
        if (bytes.length > props.getMaxImageBytes()) {
            throw new IllegalArgumentException("图片过大，上限 " + props.getMaxImageBytes() + " 字节");
        }
        return bytes;
    }

    /** 注册：绑定当前登录用户，同用户内查重，超出上限时淘汰最旧样本 */
    @Transactional
    public Map<String, Object> register(Long userId, String image, String note) {
        float[] vector = faceEngine.extract(decodeImage(image));
        List<FaceFeature> mine = faceMapper.selectByUserId(userId);

        for (FaceFeature exists : mine) {
            double score = faceEngine.similarity(vector, parseVector(exists.getFeature()));
            if (score >= props.getSimilarityThreshold()) {
                throw new IllegalArgumentException("该人脸已注册，请勿重复添加");
            }
        }

        while (mine.size() >= Math.max(1, props.getMaxSamplesPerUser())) {
            FaceFeature oldest = mine.remove(mine.size() - 1);
            faceMapper.deleteByIdAndUser(oldest.getId(), userId);
        }

        FaceFeature record = new FaceFeature();
        record.setUserId(userId);
        record.setFeature(joinVector(vector));
        record.setNote(note == null ? "" : note);
        faceMapper.insert(record);

        log.info("人脸注册成功 userId={}, count={}, mode={}", userId, mine.size() + 1, faceEngine.mode());
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("id", record.getId());
        result.put("total", mine.size() + 1);
        return result;
    }

    /**
     * 1:N 刷脸登录：全库检索，只返回命中的 userId 与分数，不返回向量。
     * 这是模块内唯一跨用户读取人脸数据的操作，调用方必须已通过算法校验。
     */
    public Match matchAny(String image) {
        return matchVector(faceEngine.extract(decodeImage(image)));
    }

    public Match matchVector(float[] query) {
        Match best = new Match(null, 0.0, null);
        for (FaceFeature record : faceMapper.selectAll()) {
            double score = faceEngine.similarity(query, parseVector(record.getFeature()));
            if (score > best.score) {
                best = new Match(record.getUserId(), score, record.getId());
            }
        }
        log.info("刷脸比对 bestScore={}, threshold={}, mode={}",
                String.format("%.4f", best.score), props.getSimilarityThreshold(), faceEngine.mode());
        if (best.score < props.getSimilarityThreshold()) {
            return new Match(null, best.score, null);
        }
        return best;
    }

    /** 1:1 验证：只在本用户样本内比对 */
    public double verify(Long userId, String image) {
        float[] query = faceEngine.extract(decodeImage(image));
        double best = 0.0;
        for (FaceFeature record : faceMapper.selectByUserId(userId)) {
            best = Math.max(best, faceEngine.similarity(query, parseVector(record.getFeature())));
        }
        return best;
    }

    /** 列表：只返回元数据，绝不把 feature 返回前端 */
    public List<Map<String, Object>> list(Long userId) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (FaceFeature record : faceMapper.selectByUserId(userId)) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", record.getId());
            item.put("userId", record.getUserId());
            item.put("note", record.getNote());
            item.put("createdTime", record.getCreatedTime() == null ? null : record.getCreatedTime().toString());
            item.put("updatedTime", record.getUpdatedTime() == null ? null : record.getUpdatedTime().toString());
            result.add(item);
        }
        return result;
    }

    /** 更新：image 为空时表示只改备注不重新采集；两条路径都强制带 user_id，防越权 */
    @Transactional
    public boolean update(Long userId, Long id, String image, String note) {
        FaceFeature existing = faceMapper.selectByIdAndUser(id, userId);
        if (existing == null) {
            return false;
        }
        String feature = existing.getFeature();
        if (image != null && !image.trim().isEmpty()) {
            feature = joinVector(faceEngine.extract(decodeImage(image)));
        }
        FaceFeature record = new FaceFeature();
        record.setId(id);
        record.setUserId(userId);
        record.setFeature(feature);
        record.setNote(note == null ? existing.getNote() : note);
        return faceMapper.updateByIdAndUser(record) > 0;
    }

    @Transactional
    public int delete(Long userId, Long id) {
        return id == null
                ? faceMapper.deleteByUserId(userId)
                : faceMapper.deleteByIdAndUser(id, userId);
    }

    private static String joinVector(float[] vector) {
        StringBuilder sb = new StringBuilder(vector.length * 12);
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(vector[i]);
        }
        return sb.toString();
    }

    private static float[] parseVector(String text) {
        if (text == null || text.trim().isEmpty()) {
            return new float[0];
        }
        String[] parts = text.split(",");
        float[] vector = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            vector[i] = Float.parseFloat(parts[i]);
        }
        return vector;
    }

    /** 比对结果：只含 userId / score / faceId，绝不含特征向量或图片 */
    public static class Match {
        private final Long userId;
        private final double score;
        private final Long faceId;

        public Match(Long userId, double score, Long faceId) {
            this.userId = userId;
            this.score = score;
            this.faceId = faceId;
        }

        public Long getUserId() {
            return userId;
        }

        public double getScore() {
            return score;
        }

        public Long getFaceId() {
            return faceId;
        }
    }
}
