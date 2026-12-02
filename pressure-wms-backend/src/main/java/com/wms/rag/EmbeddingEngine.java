package com.wms.rag;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 文本向量化抽象层（阶段2 任务2）。
 *
 * <p>DeepSeek 只提供对话接口、不提供 embedding 接口，因此向量化必须由本地内嵌模型
 * 或另一个兼容服务完成。业务层只依赖本接口，三种实现可切换：</p>
 * <ul>
 *   <li>local —— ONNX Runtime Java 进程内加载 bge-small-zh-v1.5（推荐，零部署）</li>
 *   <li>http  —— 调用外部 OpenAI 兼容 embedding 服务</li>
 *   <li>hash  —— 纯 Java 中文字符 n-gram 哈希（无模型、完全离线的兜底）</li>
 * </ul>
 *
 * <p>注意：更换实现后已有向量的语义空间会变化，需调用 /api/rag/reindex/{id} 重建索引。</p>
 */
public interface EmbeddingEngine {

    String mode();

    int dimension();

    /** 返回 L2 归一化向量 */
    float[] embed(String text);

    default Map<String, Object> details() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", mode());
        info.put("dimension", dimension());
        return info;
    }
}
