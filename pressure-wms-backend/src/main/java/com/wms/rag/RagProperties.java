package com.wms.rag;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 阶段2 任务2 配置，对应 application.yml 的 rag.* */
@Data
@Component
@ConfigurationProperties(prefix = "rag")
public class RagProperties {

    private Embedding embedding = new Embedding();

    private Chat chat = new Chat();

    /** 每个分块最大字符数 */
    private int chunkSize = 400;

    /** 相邻分块重叠字符数 */
    private int chunkOverlap = 60;

    /** 每次问答召回的分块数 */
    private int topK = 5;

    /** 低于该相似度不进入提示词 */
    private double minScore = 0.08;

    /** 单个上传文件最大字节数 */
    private int maxFileBytes = 10 * 1024 * 1024;

    /** 单个文档最多分块数，防止超大文件拖垮内存 */
    private int maxChunksPerDoc = 300;

    /** Exact-search capacity guard, not a silent truncation of the knowledge base. */
    private int maxSearchChunks = 10000;
    private int searchPageSize = 256;

    @Data
    public static class Embedding {
        /** local | http | hash */
        private String mode = "local";
        private String modelPath = "models/rag/bge-small-zh-v1.5.onnx";
        private String vocabPath = "models/rag/vocab.txt";
        private int maxSeqLength = 128;
        private int hashDimension = 512;
        private String url = "";
        private String token = "";
        private boolean allowHashFallback = true;
    }

    @Data
    public static class Chat {
        /** deepseek | mock */
        private String mode = "deepseek";
        /** 从环境变量 DEEPSEEK_API_KEY 注入，严禁写死在代码或配置文件里 */
        private String apiKey = "";
        private String baseUrl = "https://api.deepseek.com";
        private String model = "deepseek-chat";
        private double temperature = 0.3;
        private int timeoutMs = 60000;
    }
}
