package com.wms.face;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import lombok.extern.log4j.Log4j2;

import java.awt.RenderingHints;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.FloatBuffer;
import java.util.Collections;

/**
 * YuNet 人脸检测（OpenCV Zoo 2023mar ONNX，固定 640×640 输入）。
 *
 * <p>为什么需要它：SFace 的输入必须是「对齐后的人脸」。若直接把整张图居中裁剪喂给
 * SFace，任意自然图片都会得到一个看似合理的特征向量，导致非人脸图片也能刷脸登录。
 * 因此注册 / 登录前先做检测，并对五个关键点做相似变换对齐。</p>
 *
 * <p>模型输出为 12 个检测头（stride 8/16/32 各 cls/obj/bbox/kps）。
 * 实测 cls、obj 已经是 0~1 的概率，置信度 {@code sqrt(cls*obj)}：
 * 正面人脸约 0.91，非人脸图片约 0.002，官方阈值 0.6 可稳定区分。</p>
 *
 * <p>解码采用 YuNet 的 anchor-free 形式：
 * {@code cx=(gx+bbox[0])*stride}、{@code w=exp(bbox[2])*stride}，
 * 关键点相对该中心按 stride 缩放；随后映射回原图坐标。</p>
 */
@Log4j2
public class YuNetFaceDetector {

    private static final int SIZE = 640;
    private static final int[] STRIDES = {8, 16, 32};

    private final double threshold;
    private OrtEnvironment env;
    private OrtSession session;
    private String detail = "未初始化";

    public YuNetFaceDetector(String modelPath, double threshold) {
        this.threshold = threshold;
        try {
            env = OrtEnvironment.getEnvironment();
            session = env.createSession(modelPath);
            detail = "已加载 " + modelPath + "，阈值=" + threshold;
            log.info("人脸检测器就绪：{}", detail);
        } catch (Exception e) {
            session = null;
            detail = "检测器加载失败：" + e.getMessage();
            log.error("人脸检测器不可用：{}", detail, e);
        }
    }

    public boolean isReady() {
        return session != null;
    }

    public String getDetail() {
        return detail;
    }

    /** @return 置信度最高的人脸；未检测到返回 null */
    public Detection detect(BufferedImage source) {
        return detect(source, false);
    }

    public Detection detect(BufferedImage source, boolean singleFace) {
        if (session == null || source == null) {
            return null;
        }
        BufferedImage scaled = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_3BYTE_BGR);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(source, 0, 0, SIZE, SIZE, null);
        graphics.dispose();

        float[] input = toNchw(scaled);
        try (OnnxTensor tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(input),
                new long[]{1, 3, SIZE, SIZE});
             OrtSession.Result result = session.run(Collections.singletonMap("input", tensor))) {
            double bestScore = threshold;
            Detection best = null;
            java.util.List<Detection> candidates = new java.util.ArrayList<>();
            for (int stride : STRIDES) {
                float[] cls = floats(result, "cls_" + stride);
                float[] obj = floats(result, "obj_" + stride);
                float[] box = floats(result, "bbox_" + stride);
                float[] kps = floats(result, "kps_" + stride);
                int grid = SIZE / stride;
                int anchors = cls.length;
                for (int i = 0; i < anchors; i++) {
                    double score = Math.sqrt(Math.max(0.0f, cls[i]) * Math.max(0.0f, obj[i]));
                    if (score <= threshold || (!singleFace && score <= bestScore)) {
                        continue;
                    }
                    int gx = i % grid;
                    int gy = i / grid;
                    int b = i * 4;
                    int k = i * 10;
                    double cx = (gx + box[b]) * stride;
                    double cy = (gy + box[b + 1]) * stride;
                    double width = Math.exp(box[b + 2]) * stride;
                    double height = Math.exp(box[b + 3]) * stride;
                    float[] landmarks = new float[10];
                    for (int p = 0; p < 5; p++) {
                        landmarks[p * 2] = (float) (cx + kps[k + p * 2] * stride);
                        landmarks[p * 2 + 1] = (float) (cy + kps[k + p * 2 + 1] * stride);
                    }
                    Detection candidate = new Detection(score, cx, cy, width, height, landmarks);
                    candidate.offsetX = cx - gx * stride;
                    candidate.offsetY = cy - gy * stride;
                    if (singleFace) candidates.add(candidate);
                    if (score > bestScore) {
                        bestScore = score;
                        best = candidate;
                    }
                }
            }
            for (Detection other : candidates) {
                if (best.iou(other) < 0.3) {
                    throw new FaceCaptureException("MULTIPLE_FACES", "请确保画面中只有本人");
                }
            }
            return best == null ? null : best.toOriginal(source.getWidth(), source.getHeight());
        } catch (FaceCaptureException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("人脸检测失败：" + e.getMessage(), e);
        }
    }

    /** BGR / NCHW / 0-255 原始像素，YuNet 不需要归一化 */
    private static float[] toNchw(BufferedImage image) {
        int plane = SIZE * SIZE;
        float[] data = new float[3 * plane];
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                int rgb = image.getRGB(x, y);
                int index = y * SIZE + x;
                data[index] = rgb & 0xFF;
                data[plane + index] = (rgb >> 8) & 0xFF;
                data[2 * plane + index] = (rgb >> 16) & 0xFF;
            }
        }
        return data;
    }

    private static float[] floats(OrtSession.Result result, String name) throws Exception {
        OnnxValue value = result.get(name)
                .orElseThrow(() -> new IllegalStateException("模型缺少输出 " + name));
        FloatBuffer buffer = ((OnnxTensor) value).getFloatBuffer();
        float[] values = new float[buffer.remaining()];
        buffer.get(values);
        return values;
    }

    /** 检测结果；坐标在 640×640 检测空间，可用 toOriginal 映射回原图 */
    public static final class Detection {
        private final double score;
        private final double cx;
        private final double cy;
        private final double width;
        private final double height;
        private final float[] landmarks;

        private Detection(double score, double cx, double cy, double width, double height,
                          float[] landmarks) {
            this.score = score;
            this.cx = cx;
            this.cy = cy;
            this.width = width;
            this.height = height;
            this.landmarks = landmarks;
        }

        private double offsetX;
        private double offsetY;

        // YuNet 的眼部位置相对于网格。旧 SFace 模板沿用原对齐坐标。
        float[] eyePoints() {
            float[] points = landmarks.clone();
            for (int i = 0; i < points.length; i += 2) {
                points[i] -= offsetX;
                points[i + 1] -= offsetY;
            }
            return points;
        }

        double iou(Detection other) {
            double overlapW = Math.max(0, Math.min(cx + width/2, other.cx + other.width/2)
                    - Math.max(cx - width/2, other.cx - other.width/2));
            double overlapH = Math.max(0, Math.min(cy + height/2, other.cy + other.height/2)
                    - Math.max(cy - height/2, other.cy - other.height/2));
            double intersection = overlapW * overlapH;
            return intersection / (width * height + other.width * other.height - intersection);
        }

        private Detection toOriginal(int imageWidth, int imageHeight) {
            double sx = (double) imageWidth / SIZE;
            double sy = (double) imageHeight / SIZE;
            float[] points = new float[10];
            for (int p = 0; p < 5; p++) {
                points[p * 2] = (float) (landmarks[p * 2] * sx);
                points[p * 2 + 1] = (float) (landmarks[p * 2 + 1] * sy);
            }
            Detection result = new Detection(score, cx * sx, cy * sy, width * sx, height * sy, points);
            result.offsetX = offsetX * sx;
            result.offsetY = offsetY * sy;
            return result;
        }

        public double getScore() {
            return score;
        }

        public double getCx() {
            return cx;
        }

        public double getCy() {
            return cy;
        }

        public double getWidth() {
            return width;
        }

        public double getHeight() {
            return height;
        }

        public float[] getLandmarks() {
            return landmarks;
        }
    }
}
