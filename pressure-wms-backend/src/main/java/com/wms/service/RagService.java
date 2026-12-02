package com.wms.service;

import com.wms.common.exception.BusinessException;
import com.wms.entity.RagDocument;
import com.wms.mapper.RagDocumentMapper;
import com.wms.rag.ChatModel;
import com.wms.rag.EmbeddingEngine;
import com.wms.rag.RagProperties;
import com.wms.rag.TextExtractor;
import com.wms.rag.VectorCodec;
import com.wms.rag.VectorStore;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 阶段2 任务2：按用户隔离的私有知识库。
 *
 * <p>核心链路：上传 → 文本抽取 → 分块 → 向量化 → 写入内嵌向量库；
 * 更新文件会立即重建该文档的向量（实时嵌入更新），删除会级联清理向量；
 * 下载始终按 owner_user_id 校验，用户之间看不到彼此的文件与向量。</p>
 *
 * <p>原始文件存在 MySQL，不落盘、不写日志；列表接口不返回文件字节与全文。</p>
 */
@Log4j2
@Service
@RequiredArgsConstructor
public class RagService {

    private final RagDocumentMapper documentMapper;
    private final VectorStore vectorStore;
    private final EmbeddingEngine embeddingEngine;
    private final ChatModel chatModel;
    private final RagProperties props;
    private final GraphService graphService;
    private final GraphSyncService graphSyncService;
    private final TransactionTemplate transaction;

    /** 上传并立即完成向量化 */
    public Map<String, Object> upload(Long userId, String filename, String base64, String note) {
        String name = safeFilename(filename);
        byte[] fileBytes = decode(base64);
        RagDocument document = new RagDocument();
        document.setOwnerUserId(userId);
        document.setFilename(name);
        document.setFileType(TextExtractor.extension(name));
        document.setFileSize((long) fileBytes.length);
        document.setContent(fileBytes);
        document.setNote(note == null ? "" : note);
        List<VectorStore.Chunk> chunks = prepareIndex(document);
        transaction.executeWithoutResult(status -> {
            long start = System.nanoTime();
            documentMapper.insert(document);
            vectorStore.replaceDocument(document.getId(), userId, chunks);
            enqueueGraphSync(userId, document);
            logWriteTime(document, start);
        });
        return metadata(document);
    }

    /** 列表：仅元数据，不含文件字节、全文与向量 */
    public List<Map<String, Object>> list(Long userId) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (RagDocument document : documentMapper.selectByOwner(userId)) {
            result.add(metadata(document));
        }
        return result;
    }

    /** 下载：按属主校验后以 base64 返回原始文件字节 */
    public Map<String, Object> download(Long userId, Long id) {
        RagDocument document = documentMapper.selectFileByIdAndOwner(id, userId);
        if (document == null) {
            return null;
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", document.getId());
        data.put("filename", document.getFilename());
        data.put("fileType", document.getFileType());
        data.put("fileSize", document.getFileSize());
        data.put("content", document.getContent() == null ? ""
                : Base64.getEncoder().encodeToString(document.getContent()));
        data.put("textContent", document.getTextContent());
        return data;
    }

    /**
     * 更新：传了新文件就重新抽取 + 重新分块 + 重新嵌入（实时更新向量），
     * 只传备注/文件名则只改元数据；两种情况都强制带 owner_user_id。
     */
    public Map<String, Object> update(Long userId, Long id, String filename, String base64, String note) {
        RagDocument document = documentMapper.selectFileByIdAndOwner(id, userId);
        if (document == null) {
            return null;
        }
        if (note != null) {
            document.setNote(note);
        }
        String oldFilename = document.getFilename();
        List<VectorStore.Chunk> chunks = null;
        if (base64 != null && !base64.trim().isEmpty()) {
            String name = filename == null || filename.trim().isEmpty()
                    ? document.getFilename() : safeFilename(filename);
            byte[] fileBytes = decode(base64);
            document.setFilename(name);
            document.setFileType(TextExtractor.extension(name));
            document.setFileSize((long) fileBytes.length);
            document.setContent(fileBytes);

            chunks = prepareIndex(document);
        } else if (filename != null && !filename.trim().isEmpty()) {
            String name = safeFilename(filename);
            if (!TextExtractor.extension(name).equals(document.getFileType())) {
                throw new IllegalArgumentException("仅重命名时请保留原扩展名；更换类型请同时替换文件");
            }
            document.setFilename(name);
        }
        saveChanges(document, chunks, !oldFilename.equals(document.getFilename()));
        return metadata(document);
    }

    /** 用当前向量引擎重建索引：切换 local / http / hash 实现后必须执行 */
    public Map<String, Object> reindex(Long userId, Long id) {
        RagDocument document = documentMapper.selectFileByIdAndOwner(id, userId);
        if (document == null) {
            return null;
        }
        saveChanges(document, prepareIndex(document), false);
        return metadata(document);
    }

    private List<VectorStore.Chunk> prepareIndex(RagDocument document) {
        long start = System.nanoTime();
        String text = null;
        String error = null;
        try {
            text = TextExtractor.extract(document.getFilename(), document.getContent());
        } catch (IOException e) {
            error = "文本抽取失败：" + e.getMessage();
        }
        long extracted = System.nanoTime();
        List<VectorStore.Chunk> chunks = buildChunks(text);
        document.setTextContent(text);
        document.setChunkCount(chunks.size());
        applyStatus(document, text, error, chunks.size());
        log.info("RAG index chunks={} extractMs={} splitAndEmbedMs={}", chunks.size(),
                (extracted - start) / 1_000_000, (System.nanoTime() - extracted) / 1_000_000);
        return chunks;
    }

    private void saveChanges(RagDocument document, List<VectorStore.Chunk> chunks, boolean renamed) {
        transaction.executeWithoutResult(status -> {
            long start = System.nanoTime();
            if (documentMapper.updateByIdAndOwner(document) != 1) {
                throw new BusinessException("文档已被修改或删除，请刷新后重试");
            }
            if (chunks != null) {
                vectorStore.replaceDocument(document.getId(), document.getOwnerUserId(), chunks);
            }
            if (chunks != null || renamed) {
                enqueueGraphSync(document.getOwnerUserId(), document);
            }
            logWriteTime(document, start);
        });
    }

    private void logWriteTime(RagDocument document, long start) {
        log.info("RAG document write docId={} writeMs={}", document.getId(), (System.nanoTime() - start) / 1_000_000);
    }

    @Transactional
    public int delete(Long userId, Long id) {
        if (documentMapper.lockOwnedId(id, userId) == null) {
            return 0;
        }
        vectorStore.deleteDocument(id, userId);
        int rows = documentMapper.deleteByIdAndOwner(id, userId);
        if (rows > 0) {
            graphSyncService.enqueue(userId, id);
        }
        return rows;
    }

    private void enqueueGraphSync(Long userId, RagDocument document) {
        graphSyncService.enqueue(userId, document.getId());
    }

    /** 状态与能力说明，供演示与前端提示；不含密钥、文件内容或向量 */
    public Map<String, Object> status(Long userId) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("embedding", embeddingEngine.details());
        data.put("chat", chatModel.details());
        data.put("vectorStore", vectorStore.details());
        data.put("graph", graphService.status(userId));
        data.put("documentCount", documentMapper.countByOwner(userId));
        data.put("chunkCount", vectorStore.countChunks(userId));
        data.put("chunkSize", props.getChunkSize());
        data.put("chunkOverlap", props.getChunkOverlap());
        data.put("topK", props.getTopK());
        data.put("minScore", props.getMinScore());
        data.put("maxFileBytes", props.getMaxFileBytes());
        data.put("supportedTypes", new String[]{
                "txt", "md", "csv", "json", "log", "xml", "html", "pdf", "docx", "xlsx"});
        return data;
    }

    /** 按字符滑窗切分，优先在句末断开，保留重叠以维持上下文 */
    private List<VectorStore.Chunk> buildChunks(String text) {
        List<VectorStore.Chunk> chunks = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return chunks;
        }
        int size = Math.max(80, props.getChunkSize());
        int overlap = Math.max(0, Math.min(props.getChunkOverlap(), size / 2));
        int start = 0;
        List<String> pieces = new ArrayList<>();
        while (start < text.length() && pieces.size() < props.getMaxChunksPerDoc()) {
            int end = Math.min(start + size, text.length());
            if (end < text.length()) {
                int best = -1;
                for (int i = end; i > start + size / 2; i--) {
                    char c = text.charAt(i - 1);
                    if (c == '。' || c == '！' || c == '？' || c == '\n'
                            || c == '；' || c == '.' || c == ';') {
                        best = i;
                        break;
                    }
                }
                if (best > 0) {
                    end = best;
                }
            }
            String piece = text.substring(start, end).trim();
            if (!piece.isEmpty()) {
                pieces.add(piece);
            }
            if (end >= text.length()) {
                start = text.length();
                break;
            }
            start = Math.max(start + 1, end - overlap);
        }
        if (start < text.length()) {
            throw new IllegalArgumentException("文档内容过长，请拆分后上传，避免遗漏末尾资料");
        }
        for (String piece : pieces) {
            float[] vector = embeddingEngine.embed(piece);
            chunks.add(new VectorStore.Chunk(chunks.size(), piece, VectorCodec.normalize(vector)));
        }
        return chunks;
    }

    private static void applyStatus(RagDocument document, String text, String error, int chunks) {
        if (error != null) {
            document.setStatus("ERROR");
            document.setErrorMsg(error);
        } else if (text == null) {
            document.setStatus("UNSUPPORTED");
            document.setErrorMsg("该类型暂不支持文本抽取，文件仍可下载，但不参与问答检索");
        } else if (text.trim().isEmpty() || chunks == 0) {
            document.setStatus("NO_TEXT");
            document.setErrorMsg("未抽取到可向量化的文本内容");
        } else {
            document.setStatus("READY");
            document.setErrorMsg("");
        }
    }

    private static Map<String, Object> metadata(RagDocument document) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", document.getId());
        item.put("filename", document.getFilename());
        item.put("fileType", document.getFileType());
        item.put("fileSize", document.getFileSize());
        item.put("chunkCount", document.getChunkCount() == null ? 0 : document.getChunkCount());
        item.put("status", document.getStatus());
        item.put("errorMsg", document.getErrorMsg());
        item.put("note", document.getNote());
        item.put("createdTime", document.getCreatedTime() == null ? null : document.getCreatedTime().toString());
        item.put("updatedTime", document.getUpdatedTime() == null ? null : document.getUpdatedTime().toString());
        return item;
    }

    private byte[] decode(String base64) {
        if (base64 == null || base64.trim().isEmpty()) {
            throw new IllegalArgumentException("文件内容不能为空");
        }
        String raw = base64;
        int comma = raw.indexOf(',');
        if (raw.startsWith("data:") && comma > 0) {
            raw = raw.substring(comma + 1);
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(raw.replaceAll("\\s", ""));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("文件内容必须是 base64 编码");
        }
        if (bytes.length == 0) {
            throw new IllegalArgumentException("文件内容为空");
        }
        if (bytes.length > props.getMaxFileBytes()) {
            throw new IllegalArgumentException("文件过大，上限 " + props.getMaxFileBytes() + " 字节");
        }
        return bytes;
    }

    private static String safeFilename(String filename) {
        if (filename == null || filename.trim().isEmpty()) {
            throw new IllegalArgumentException("文件名不能为空");
        }
        String name = filename.replace('\\', '/');
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\r\\n\\u0000]", "").trim();
        if (name.isEmpty()) {
            throw new IllegalArgumentException("文件名不合法");
        }
        if (name.length() > 200) {
            name = name.substring(name.length() - 200);
        }
        return name;
    }
}
