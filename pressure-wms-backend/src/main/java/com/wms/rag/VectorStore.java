package com.wms.rag;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 向量库抽象层（阶段2 任务2）。
 *
 * <p>默认实现 JdbcVectorStore：向量以逗号分隔 float 存在 MySQL rag_chunk.embedding，
 * 检索时在 Java 进程内做余弦相似度计算，属于「内嵌向量库」，无需额外部署 Chroma/Milvus。
 * 后续如需换成专业向量数据库，只要实现本接口并改一处 Bean 装配，业务代码不用动。</p>
 */
public interface VectorStore {

    String mode();

    /** 文档内容变化时整篇重建索引：先删旧分块，再批量写入新向量（实时嵌入更新） */
    void replaceDocument(long docId, long ownerId, List<Chunk> chunks);

    /** 只在 ownerId 自己的向量里检索，实现用户间隐私隔离 */
    List<Hit> search(long ownerId, float[] query, String queryText, int topK, double minScore);

    void deleteDocument(long docId, long ownerId);

    long countChunks(long ownerId);

    default Map<String, Object> details() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", mode());
        return info;
    }

    /** 待入库的分块，vector 由 EmbeddingEngine 生成并已归一化 */
    class Chunk {
        private final int index;
        private final String text;
        private final float[] vector;

        public Chunk(int index, String text, float[] vector) {
            this.index = index;
            this.text = text;
            this.vector = vector;
        }

        public int getIndex() {
            return index;
        }

        public String getText() {
            return text;
        }

        public float[] getVector() {
            return vector;
        }
    }

    /** 命中结果，供提示词拼接与前端引用展示 */
    class Hit {
        private final long docId;
        private final String filename;
        private final int chunkIndex;
        private final String text;
        private final double score;

        public Hit(long docId, String filename, int chunkIndex, String text, double score) {
            this.docId = docId;
            this.filename = filename;
            this.chunkIndex = chunkIndex;
            this.text = text;
            this.score = score;
        }

        public long getDocId() {
            return docId;
        }

        public String getFilename() {
            return filename;
        }

        public int getChunkIndex() {
            return chunkIndex;
        }

        public String getText() {
            return text;
        }

        public double getScore() {
            return score;
        }
    }
}
