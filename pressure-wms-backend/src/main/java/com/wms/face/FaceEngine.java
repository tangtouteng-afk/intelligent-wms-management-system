package com.wms.face;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 人脸算法抽象层（阶段2 任务1 的可插拔接口）。
 *
 * <p>业务层只依赖本接口，不关心算法跑在哪里。三种实现可随时切换，
 * FaceController / FaceService / 前端页面均无需改动：</p>
 * <ul>
 *   <li>mock  —— 确定性哈希向量，仅用于接口链路联调与自测，不代表真实识别能力</li>
 *   <li>http  —— 调用独立算法服务（Python / 云 API），配置 face.engine.url</li>
 *   <li>local —— ONNX Runtime Java 直接加载 ArcFace 模型（全 Java 内嵌方案）</li>
 * </ul>
 */
public interface FaceEngine {

    /** 实现标识，供 /api/face/status 与演示说明使用 */
    String mode();

    /**
     * 从图片字节中提取 L2 归一化特征向量。
     * 实现必须只在内存中处理图片，不落盘、不写日志。
     *
     * @param image 原始图片字节（jpeg/png）
     * @return 归一化特征向量
     * @throws IllegalArgumentException 图片为空、无人脸或算法不可用
     */
    float[] extract(byte[] image);

    /**
     * 供 /api/face/status 展示的算法实现状态（不含任何隐私数据）。
     * 具体实现可覆盖，例如 local 模式返回模型是否加载成功、权重路径等。
     */
    default Map<String, Object> details() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", mode());
        return info;
    }

    /** 余弦相似度；因向量已归一化，等价于点积 */
    default double similarity(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length) {
            return 0.0;
        }
        double dot = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return dot;
    }
}
