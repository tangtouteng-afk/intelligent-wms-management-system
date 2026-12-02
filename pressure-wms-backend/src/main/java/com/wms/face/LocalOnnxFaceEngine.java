package com.wms.face;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtSession;
import com.wms.ai.ModelPathResolver;
import lombok.extern.log4j.Log4j2;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.nio.FloatBuffer;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 阶段2 任务1「local」实现：ONNX Runtime Java 全内嵌人脸特征提取。
 *
 * <p>整个算法跑在 Spring Boot 进程内：无 Python、无 8000 端口、无外部服务，
 * 也不引入 OpenCV native 库。图片只在内存中解码与预处理，不落盘。</p>
 *
 * <p>默认权重为 OpenCV Zoo 的 SFace（112x112 输入，输出 128 维特征）。
 * 输入名 / 输出名在运行时从模型读取，换成 ArcFace 等同类 ONNX 模型时只需改配置。</p>
 *
 * <p>按 SFace 官方流程：先用 YuNet 检测人脸并取五个关键点，再做相似变换对齐到 112×112，
 * 最后才送入 SFace。未检测到人脸时直接拒绝，避免「任意图片都能刷脸登录」。</p>
 *
 * <p>模型缺失或加载失败时按 face.engine.allow-mock-fallback 降级到 mock，
 * 保证系统仍能启动与联调，/api/face/status 会明确显示降级原因。</p>
 */
@Log4j2
public class LocalOnnxFaceEngine implements FaceEngine {

    private final FaceProperties props;
    private final FaceEngine fallback;

    /** SFace 官方 112×112 对齐参考点：左眼、右眼、鼻尖、左嘴角、右嘴角 */
    private static final float[][] ALIGN_REFERENCE = {
            {38.2946f, 51.6963f}, {73.5318f, 51.5014f}, {56.0252f, 71.7366f},
            {41.5493f, 92.3655f}, {70.7299f, 92.2041f}
    };

    private OrtEnvironment env;
    private OrtSession session;
    private YuNetFaceDetector detector;
    private String inputName;
    private String outputName;
    private PassiveLivenessModel passiveModel;
    private Path modelPath;
    private String detail = "未初始化";

    public LocalOnnxFaceEngine(FaceProperties props) {
        this.props = props;
        this.fallback = props.isAllowMockFallback() ? new MockFaceEngine() : null;
        init();
    }

    private void init() {
        Path path = ModelPathResolver.resolve(props.getModelPath());
        if (path == null) {
            detail = "未找到模型文件：" + props.getModelPath() + "（见 docs/stage2/MODELS.md）";
            log.warn("人脸 local 模式降级：{}", detail);
            return;
        }
        try {
            env = OrtEnvironment.getEnvironment();
            session = env.createSession(path.toString());
            inputName = session.getInputNames().iterator().next();
            outputName = session.getOutputNames().iterator().next();
            modelPath = path;
            if (props.isRequireDetection()) {
                Path detectorPath = ModelPathResolver.resolve(props.getDetectorModelPath());
                if (detectorPath == null) {
                    session = null;
                    detail = "人脸检测模型缺失：" + props.getDetectorModelPath()
                            + "（见 docs/stage2/MODELS.md；缺失时禁止刷脸，避免任意图片通过）";
                    log.warn("人脸 local 模式降级：{}", detail);
                    return;
                }
                detector = new YuNetFaceDetector(detectorPath.toString(),
                        props.getDetectionThreshold());
                if (!detector.isReady()) {
                    session = null;
                    detail = detector.getDetail();
                    log.warn("人脸 local 模式降级：{}", detail);
                    return;
                }
            }
            if (props.isLivenessEnabled()) {
                passiveModel = PassiveLivenessModel.load(ModelPathResolver.resolve(props.getPassiveModelPath()));
            }
            detail = "已加载 " + path + "，输入=" + session.getInputNames()
                    + "，输出=" + session.getOutputNames()
                    + (detector == null ? "（未启用人脸检测）" : "；检测=" + detector.getDetail());
            log.info("人脸 local 模式就绪：{}", detail);
        } catch (Exception e) {
            session = null;
            detail = "模型加载失败：" + e.getMessage();
            log.error("人脸 local 模式降级：{}", detail, e);
        }
    }

    @Override
    public String mode() {
        return session != null ? "local" : "local-fallback";
    }

    @Override
    public float[] extract(byte[] image) {
        if (image == null || image.length == 0) {
            throw new IllegalArgumentException("图片为空");
        }
        if (session == null) {
            if (fallback != null) {
                return fallback.extract(image);
            }
            throw new IllegalArgumentException("本地人脸模型不可用：" + detail);
        }
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(image));
            if (source == null) {
                throw new IllegalArgumentException("无法解码图片，请使用 jpg / png 格式");
            }
            return embed(source, detector == null ? null : detector.detect(source));
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("本地人脸推理失败：" + e.getMessage(), e);
        }
    }

    public boolean livenessReady() {
        return session != null && detector != null && detector.isReady() && passiveModel != null;
    }

    public LiveFrame observe(BufferedImage source) {
        if (!livenessReady()) throw new IllegalArgumentException("活体模型未就绪");
        YuNetFaceDetector.Detection face = detector.detect(source, true);
        if (face == null) throw new FaceCaptureException("NO_FACE", "请正对镜头，露出完整面部");
        float[] p = face.eyePoints();
        double dx = p[2] - p[0], dy = p[3] - p[1];
        double distance = Math.hypot(dx, dy);
        if (distance < 18) throw new FaceCaptureException("SMALL_FACE", "请靠近镜头");
        double yaw = ((p[4] - (p[0]+p[2])/2) * dx + (p[5] - (p[1]+p[3])/2) * dy)
                / (distance * distance);
        if (!Double.isFinite(yaw) || Math.abs(yaw) > 0.23) {
            throw new FaceCaptureException("POSE", "请自然面向摄像头");
        }
        double light = faceBrightness(source, face);
        if (light < 48 || light > 225) {
            throw new FaceCaptureException("LIGHT", "请调整光线，避免面部过暗或过亮");
        }
        try {
            double score = passiveModel.score(source, face);
            return new LiveFrame(embed(source, face), score, face.getScore() - Math.abs(yaw));
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("活体模型推理失败", e);
        }
    }

    private static double faceBrightness(BufferedImage image, YuNetFaceDetector.Detection face) {
        double sum = 0;
        for (int row = -3; row <= 3; row++) {
            for (int col = -3; col <= 3; col++) {
                int x = Math.max(0, Math.min(image.getWidth() - 1, (int) (face.getCx() + col * face.getWidth() / 10)));
                int y = Math.max(0, Math.min(image.getHeight() - 1, (int) (face.getCy() + row * face.getHeight() / 10)));
                int rgb = image.getRGB(x, y);
                sum += 0.299 * ((rgb >>> 16) & 255) + 0.587 * ((rgb >>> 8) & 255) + 0.114 * (rgb & 255);
            }
        }
        return sum / 49;
    }

    private float[] embed(BufferedImage source, YuNetFaceDetector.Detection detection) throws Exception {
        int size = props.getInputSize();
        float[] pixels = preprocess(source, size, detection);
        try (OnnxTensor input = OnnxTensor.createTensor(env, FloatBuffer.wrap(pixels),
                new long[]{1, 3, size, size});
             OrtSession.Result result = session.run(Collections.singletonMap(inputName, input))) {
            OnnxValue value = result.get(outputName).orElse(result.get(0));
            FloatBuffer buffer = ((OnnxTensor) value).getFloatBuffer();
            float[] vector = new float[buffer.remaining()];
            buffer.get(vector);
            return normalize(vector);
        }
    }

    /** 检测 → 五点对齐（或退化裁剪）→ 112×112 → NCHW float → (p-127.5)/127.5 */
    private float[] preprocess(BufferedImage source, int size, YuNetFaceDetector.Detection detection) {
        BufferedImage face = detector == null ? centerCrop(source, size)
                : alignToReference(source, detection, size);
        boolean rgb = !"BGR".equalsIgnoreCase(props.getChannelOrder());
        float[] data = new float[3 * size * size];
        int plane = size * size;
        for (int row = 0; row < size; row++) {
            for (int col = 0; col < size; col++) {
                int pixel = face.getRGB(col, row);
                int r = (pixel >> 16) & 0xFF;
                int g = (pixel >> 8) & 0xFF;
                int b = pixel & 0xFF;
                int index = row * size + col;
                data[index] = scale(rgb ? r : b);
                data[plane + index] = scale(g);
                data[2 * plane + index] = scale(rgb ? b : r);
            }
        }
        return data;
    }

    /** 未启用检测时的居中正方形裁剪（仅用于显式关闭 require-detection 的调试场景） */
    private BufferedImage centerCrop(BufferedImage source, int size) {
        int width = source.getWidth();
        int height = source.getHeight();
        int side = Math.min(width, height);
        int x = (width - side) / 2;
        int y = "top".equalsIgnoreCase(props.getCropMode()) ? 0 : (height - side) / 2;
        BufferedImage crop = source.getSubimage(x, y, side, side);
        BufferedImage scaled = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = scaled.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(crop, 0, 0, size, size, null);
        graphics.dispose();
        return scaled;
    }

    /** 用两只眼睛估计相似变换，把原图人脸对齐到 SFace 的 112×112 参考坐标 */
    private static BufferedImage alignToReference(BufferedImage source,
                                                  YuNetFaceDetector.Detection detection,
                                                  int size) {
        if (detection == null) {
            throw new FaceCaptureException("NO_FACE", "未检测到清晰人脸，请正对摄像头、露出完整面部后重试");
        }
        float[] points = detection.getLandmarks();
        double x0 = points[0];
        double y0 = points[1];
        double x1 = points[2];
        double y1 = points[3];
        double dx = x1 - x0;
        double dy = y1 - y0;
        double ddx = ALIGN_REFERENCE[1][0] - ALIGN_REFERENCE[0][0];
        double ddy = ALIGN_REFERENCE[1][1] - ALIGN_REFERENCE[0][1];
        double srcLen = Math.sqrt(dx * dx + dy * dy);
        if (srcLen < 1.0) {
            throw new FaceCaptureException("INVALID_LANDMARKS", "人脸关键点异常，请换一张正面照片");
        }
        double scale = Math.sqrt(ddx * ddx + ddy * ddy) / srcLen;
        double rotation = Math.atan2(ddy, ddx) - Math.atan2(dy, dx);
        double a = scale * Math.cos(rotation);
        double b = scale * Math.sin(rotation);
        double tx = ALIGN_REFERENCE[0][0] - (a * x0 - b * y0);
        double ty = ALIGN_REFERENCE[0][1] - (b * x0 + a * y0);
        double denom = a * a + b * b;
        BufferedImage out = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int row = 0; row < size; row++) {
            for (int col = 0; col < size; col++) {
                double u = col - tx;
                double v = row - ty;
                double sx = (a * u + b * v) / denom;
                double sy = (-b * u + a * v) / denom;
                out.setRGB(col, row, sample(source, sx, sy));
            }
        }
        return out;
    }

    /** 双线性采样；越界填中性灰，避免黑边被当成特征 */
    private static int sample(BufferedImage image, double x, double y) {
        int width = image.getWidth();
        int height = image.getHeight();
        if (x < 0 || y < 0 || x >= width - 1 || y >= height - 1) {
            return 0x7F7F7F;
        }
        int x0 = (int) x;
        int y0 = (int) y;
        double fx = x - x0;
        double fy = y - y0;
        int rgb = 0;
        for (int channel = 0; channel < 3; channel++) {
            int shift = 16 - channel * 8;
            double top = ((image.getRGB(x0, y0) >> shift) & 0xFF) * (1 - fx)
                    + ((image.getRGB(x0 + 1, y0) >> shift) & 0xFF) * fx;
            double bottom = ((image.getRGB(x0, y0 + 1) >> shift) & 0xFF) * (1 - fx)
                    + ((image.getRGB(x0 + 1, y0 + 1) >> shift) & 0xFF) * fx;
            int value = (int) Math.round(top * (1 - fy) + bottom * fy);
            rgb |= Math.max(0, Math.min(255, value)) << shift;
        }
        return rgb;
    }

    private static float scale(int pixel) {
        return (pixel - 127.5f) / 127.5f;
    }

    private static float[] normalize(float[] vector) {
        double sum = 0.0;
        for (float value : vector) {
            sum += value * value;
        }
        double norm = Math.sqrt(sum);
        if (norm <= 0.0) {
            throw new IllegalArgumentException("模型未返回有效特征向量");
        }
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) (vector[i] / norm);
        }
        return vector;
    }

    @Override
    public Map<String, Object> details() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", mode());
        info.put("ready", session != null);
        info.put("modelPath", modelPath == null ? null : modelPath.toString());
        info.put("detail", detail);
        info.put("inputSize", props.getInputSize());
        info.put("channelOrder", props.getChannelOrder());
        info.put("cropMode", props.getCropMode());
        info.put("requireDetection", props.isRequireDetection());
        info.put("detectorReady", detector != null && detector.isReady());
        info.put("detectorModelPath", props.getDetectorModelPath());
        info.put("detectionThreshold", props.getDetectionThreshold());
        info.put("fallback", session == null && fallback != null);
        return info;
    }
}
