package com.wms.face;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 联调占位实现：用图片 SHA-256 构造确定性的 512 维向量。
 *
 * <p>同一张图片 → 完全相同向量（相似度 1.0）；不同图片 → 接近 0，
 * 因此可完整验证「注册 → 刷脸登录 → 更新 → 删除 → 按用户隔离」链路。</p>
 *
 * <p><b>注意：这不是人脸识别</b>。摄像头连续抓帧的字节不同，mock 模式下无法匹配，
 * 自测请用「上传同一张图片」方式。演示前必须切换为 http 或 local 实现。</p>
 */
public class MockFaceEngine implements FaceEngine {

    private static final int DIM = 512;

    @Override
    public String mode() {
        return "mock";
    }

    @Override
    public float[] extract(byte[] image) {
        if (image == null || image.length == 0) {
            throw new IllegalArgumentException("图片为空");
        }
        byte[] digest;
        try {
            digest = MessageDigest.getInstance("SHA-256").digest(image);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
        float[] vector = new float[DIM];
        for (int i = 0; i < DIM; i++) {
            int b = digest[i % digest.length] & 0xFF;
            vector[i] = b / 127.5f - 1.0f;
        }
        return normalize(vector);
    }

    private static float[] normalize(float[] v) {
        double sum = 0.0;
        for (float x : v) {
            sum += x * x;
        }
        double norm = Math.sqrt(sum);
        if (norm == 0.0) {
            // 极端情况下给一个稳定的默认值，保证同一输入仍然确定
            v[0] = 1.0f;
            return v;
        }
        for (int i = 0; i < v.length; i++) {
            v[i] = (float) (v[i] / norm);
        }
        return v;
    }

    /** 供自测脚本生成可重复的图片字节，避免依赖外部图片文件 */
    public static byte[] sampleImage(String seed) {
        return ("wms-face-sample:" + seed).getBytes(StandardCharsets.UTF_8);
    }
}
