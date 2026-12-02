package com.wms.rag;

import com.wms.mapper.RagChunkMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 阶段2 任务2 的可插拔装配：切换向量化 / 生成模型 / 向量库实现都只改这里，
 * RagService、ChatService 与前端页面无需改动。
 */
@Configuration
public class RagEngineConfiguration {

    @Bean
    public EmbeddingEngine embeddingEngine(RagProperties props) {
        String mode = props.getEmbedding().getMode() == null
                ? "local" : props.getEmbedding().getMode().toLowerCase();
        if ("http".equals(mode)) {
            return new HttpEmbeddingEngine(props.getEmbedding());
        }
        if ("hash".equals(mode)) {
            return new HashingEmbeddingEngine(props.getEmbedding().getHashDimension());
        }
        return new LocalOnnxEmbeddingEngine(props.getEmbedding());
    }

    @Bean
    public ChatModel chatModel(RagProperties props) {
        String mode = props.getChat().getMode() == null
                ? "deepseek" : props.getChat().getMode().toLowerCase();
        if ("mock".equals(mode)) {
            return new MockChatModel();
        }
        return new DeepSeekChatModel(props.getChat());
    }

    @Bean
    public VectorStore vectorStore(RagChunkMapper chunkMapper, RagProperties props) {
        // 内嵌向量库；若接入 Chroma/Milvus，只需替换为另一个 VectorStore 实现
        return new JdbcVectorStore(chunkMapper, props);
    }
}
