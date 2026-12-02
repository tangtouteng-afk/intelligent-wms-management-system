package com.wms.rag;

import com.wms.entity.RagChunk;
import com.wms.mapper.RagChunkMapper;
import lombok.RequiredArgsConstructor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 内嵌向量库实现：MySQL rag_chunk 表存向量，Java 进程内做余弦检索。
 *
 * <p>零额外部署、零额外端口，最贴合「加在已有系统上」。检索时先以 SQL 的
 * owner_user_id 条件把范围限定在当前用户，再做相似度计算，天然实现隐私隔离。</p>
 *
 * <p>数据量小（演示级别）时全量计算足够快；若后续数据量大，可把本类替换为
 * Chroma / Milvus 实现，业务层只依赖 VectorStore 接口。</p>
 */
@RequiredArgsConstructor
public class JdbcVectorStore implements VectorStore {

    private final RagChunkMapper chunkMapper;
    private final RagProperties props;

    @Override
    public String mode() {
        return "jdbc-mysql";
    }

    @Override
    public void replaceDocument(long docId, long ownerId, List<Chunk> chunks) {
        chunkMapper.deleteByDocAndOwner(docId, ownerId);
        if (chunks == null || chunks.isEmpty()) {
            return;
        }
        List<RagChunk> rows = new ArrayList<>();
        for (Chunk chunk : chunks) {
            RagChunk row = new RagChunk();
            row.setDocId(docId);
            row.setOwnerUserId(ownerId);
            row.setChunkIndex(chunk.getIndex());
            row.setContent(chunk.getText());
            row.setEmbedding(VectorCodec.join(chunk.getVector()));
            rows.add(row);
        }
        chunkMapper.insertBatch(rows);
    }

    @Override
    public List<Hit> search(long ownerId, float[] query, String queryText, int topK, double minScore) {
        int capacity = Math.max(1, Math.min(props.getMaxSearchChunks(), 100000));
        int pageSize = Math.max(1, Math.min(props.getSearchPageSize(), 1000));
        int limit = Math.max(1, Math.min(topK, 100));
        if (chunkMapper.countByOwner(ownerId) > capacity) throw capacityExceeded(capacity);
        java.util.PriorityQueue<Hit> best = new java.util.PriorityQueue<>(Comparator.comparingDouble(Hit::getScore));
        Set<String> queryTerms = queryText == null ? Set.of() : terms(queryText);
        long afterId = 0;
        int scanned = 0;
        while (true) {
            List<RagChunk> rows = chunkMapper.selectSearchPage(ownerId, afterId, pageSize);
            if (rows.isEmpty()) break;
            for (RagChunk row : rows) {
                if (++scanned > capacity) throw capacityExceeded(capacity);
                afterId = row.getId();
                float[] vector = VectorCodec.parse(row.getEmbedding());
                double score = VectorCodec.cosine(query, vector);
                // 词面重合的微小加权：中文短查询、词哈希兜底模式下召回更稳定
                score += 0.15 * lexicalOverlap(queryTerms, row.getContent());
                if (score >= minScore) {
                    best.add(new Hit(row.getDocId() == null ? 0L : row.getDocId(),
                            row.getFilename(), row.getChunkIndex() == null ? 0 : row.getChunkIndex(),
                            row.getContent(), score));
                    if (best.size() > limit) best.poll();
                }
            }
            if (rows.size() < pageSize) break;
        }
        List<Hit> hits = new ArrayList<>(best);
        hits.sort(Comparator.comparingDouble(Hit::getScore).reversed());
        return hits;
    }

    private static IllegalArgumentException capacityExceeded(int capacity) {
        return new IllegalArgumentException("当前知识库超过精确检索容量（" + capacity + "个分块），请减少文档或配置专业向量检索服务；本次未截断检索范围");
    }

    @Override
    public void deleteDocument(long docId, long ownerId) {
        chunkMapper.deleteByDocAndOwner(docId, ownerId);
    }

    @Override
    public long countChunks(long ownerId) {
        return chunkMapper.countByOwner(ownerId);
    }

    /** 中文 bigram + 英文词的覆盖率，取值 0~1 */
    private static double lexicalOverlap(Set<String> terms, String text) {
        if (text == null || terms.isEmpty()) {
            return 0.0;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        int matched = 0;
        for (String term : terms) {
            if (lower.contains(term)) {
                matched++;
            }
        }
        return (double) matched / terms.size();
    }

    private static Set<String> terms(String text) {
        Set<String> result = new HashSet<>();
        String lower = text.toLowerCase(Locale.ROOT);
        StringBuilder cjk = new StringBuilder();
        StringBuilder word = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (Character.isWhitespace(c) || (!Character.isLetterOrDigit(c) && c != '_')) {
                if (word.length() >= 2) {
                    result.add(word.toString());
                }
                word.setLength(0);
            } else if (c >= '\u4e00' && c <= '\u9fff') {
                cjk.append(c);
            } else {
                word.append(c);
            }
        }
        if (word.length() >= 2) {
            result.add(word.toString());
        }
        for (int i = 0; i + 1 < cjk.length(); i++) {
            result.add(cjk.substring(i, i + 2));
        }
        if (cjk.length() == 1) {
            result.add(cjk.toString());
        }
        return result;
    }

    @Override
    public Map<String, Object> details() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", mode());
        info.put("storage", "MySQL rag_chunk.embedding（逗号分隔归一化 float）");
        info.put("search", "Java 进程内余弦相似度 + 词面重合加权");
        info.put("maxSearchChunks", Math.max(1, Math.min(props.getMaxSearchChunks(), 100000)));
        info.put("searchMemory", "分页读取 + 有界 Top-K；超容量明确拒绝，不截断知识库");
        info.put("isolation", "SQL WHERE owner_user_id，用户间向量不可互见");
        return info;
    }
}
