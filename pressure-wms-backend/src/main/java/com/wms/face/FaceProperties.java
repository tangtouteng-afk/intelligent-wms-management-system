package com.wms.face;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 人脸模块配置，对应 application.yml 的 face.engine.* */
@Data
@Component
@ConfigurationProperties(prefix = "face.engine")
public class FaceProperties {

    private boolean livenessEnabled = true;
    private String passiveModelPath = "models/face/2.7_80x80_MiniFASNetV2.onnx";
    private double passiveThreshold = 0.85;
    private int passiveMinFrames = 5;
    private long passiveWindowMs = 1600;
    private int challengeSeconds = 30;

    /** mock | http | local */
    private String mode = "mock";

    /** http 模式下的算法服务地址 */
    private String url = "http://127.0.0.1:8000";

    /** http 模式下的服务间令牌（X-Service-Token） */
    private String token = "";

    /** 余弦相似度阈值，>= 阈值判定为同一人 */
    private double similarityThreshold = 0.45;

    /** 每个用户最多保留的人脸样本数 */
    private int maxSamplesPerUser = 5;

    /** 单张图片最大字节数 */
    private int maxImageBytes = 8 * 1024 * 1024;

    /** local 模式：SFace / ArcFace ONNX 权重路径（相对路径自动兼容两种工作目录） */
    private String modelPath = "models/face/sface.onnx";

    /** local 模式：YuNet 人脸检测 ONNX 权重路径（缺失时禁止刷脸，避免任意图片通过） */
    private String detectorModelPath = "models/face/yunet.onnx";

    /** local 模式：检测置信度阈值 sqrt(cls*obj)，官方默认 0.6 */
    private double detectionThreshold = 0.6;

    /** local 模式：是否强制先检测人脸；关闭后退化为不安全模式，仅用于无检测模型的离线调试 */
    private boolean requireDetection = true;

    /** local 模式：模型输入边长，SFace / ArcFace 均为 112 */
    private int inputSize = 112;

    /** local 模式：通道顺序，RGB（SFace 官方 blobFromImage swapRB=true）或 BGR */
    private String channelOrder = "RGB";

    /** local 模式：裁剪方式 center=正中正方形，top=上部正方形（自拍人脸偏上时可试） */
    private String cropMode = "center";

    /** local 模式：模型缺失 / 加载失败时是否自动降级到 mock，保证系统仍可启动演示 */
    private boolean allowMockFallback = true;
}
