package com.wms.service;

import com.wms.graph.*;
import com.wms.entity.RagDocument;
import com.wms.mapper.GraphSyncJobMapper;
import com.wms.mapper.RagDocumentMapper;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.stream.Collectors;

/** 图谱查询门面；存储、抽取、遍历各自独立，身份始终由调用方的会话提供。 */
@Service
@Log4j2
@RequiredArgsConstructor
public class GraphService {
    private final GraphStore store;
    private final KnowledgeExtractor extractor;
    private final RagDocumentMapper documents;
    private final GraphProperties properties;
    private final GraphSyncJobMapper jobs;

    public boolean syncDocument(long ownerId, long docId, String filename, String text) {
        if (!properties.isEnabled()) return false;
        try {
            store.replaceDocument(ownerId, docId, filename,
                    extractor.extract(text, properties.getMaxEntitiesPerDoc()));
            return true;
        } catch (RuntimeException error) {
            log.warn("图谱待重试 owner={}, doc={}", ownerId, docId);
            return false;
        }
    }

    public void deleteDocument(long ownerId, long docId) { store.deleteDocument(ownerId, docId); }

    public Map<String, Object> status(long ownerId) {
        Map<String, Object> result = new LinkedHashMap<>();
        boolean available = properties.isEnabled() && store.available();
        result.put("enabled", properties.isEnabled()); result.put("available", available);
        result.put("store", store.details()); result.put("defaultDepth", safeDepth(0));
        result.put("maxDepth", Math.max(1, Math.min(3, properties.getMaxDepth())));
        result.put("maxNodes", Math.max(1, properties.getMaxNodesPerView()));
        result.put("pendingDocuments", jobs.pendingIds(ownerId).size());
        result.put("entities", 0); result.put("relations", 0); result.put("documents", 0);
        if (available) {
            try { result.putAll(store.stats(ownerId)); }
            catch (RuntimeException e) { result.put("available", false); }
        }
        if (Boolean.FALSE.equals(result.get("available"))) {
            result.put("note", properties.isEnabled() ? "图谱服务暂不可用；同步任务已保留，问答可使用 RAG" : "图谱功能已关闭");
        }
        return result;
    }

    public Map<String, Object> subgraph(long ownerId, String keyword, int depth) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("keyword", keyword == null ? "" : keyword.trim()); result.put("depth", safeDepth(depth));
        result.put("nodes", List.of()); result.put("links", List.of()); result.put("seeds", List.of());
        result.put("available", false); result.put("truncated", false);
        if (!properties.isEnabled()) { result.put("note", "图谱功能已关闭"); return result; }
        try {
            GraphTraversal.Projection projection = project(visibleSnapshot(ownerId), keyword, false, safeDepth(depth));
            result.putAll(projection.view()); result.put("available", true);
            if (projection.getNodes().isEmpty()) result.put("note", "没有匹配的已同步图谱，请上传资料或重建图谱");
        } catch (RuntimeException e) { result.put("note", "图谱服务暂不可用，请稍后刷新"); }
        return result;
    }

    public List<Map<String, Object>> searchEntities(long ownerId, String keyword) {
        return extractNodeMaps(subgraph(ownerId, keyword, 1).get("nodes")).stream()
                .filter(n -> !"文档".equals(n.get("type")))
                .limit(50)
                .collect(Collectors.toList());
    }

    private static List<Map<String, Object>> extractNodeMaps(Object rawNodes) {
        if (!(rawNodes instanceof List<?>)) {
            return List.of();
        }
        List<Map<String, Object>> nodes = new ArrayList<>();
        for (Object item : (List<?>) rawNodes) {
            if (item instanceof Map<?, ?>) {
                Map<String, Object> node = new LinkedHashMap<>();
                for (Map.Entry<?, ?> entry : ((Map<?, ?>) item).entrySet()) {
                    if (entry.getKey() != null) {
                        node.put(String.valueOf(entry.getKey()), entry.getValue());
                    }
                }
                nodes.add(node);
            }
        }
        return nodes;
    }

    public GraphContext context(long ownerId, String question) {
        GraphContext result = new GraphContext();
        if (!properties.isEnabled()) { result.setNote("图谱功能已关闭，本次使用 RAG"); return result; }
        try {
            GraphTraversal.Projection projection = project(visibleSnapshot(ownerId), question, true, safeDepth(0));
            result.setSeeds(projection.getSeeds()); result.setView(projection.view());
            result.setNodes(projection.getNodes().size()); result.setLinks(projection.getLinks().size());
            result.setFacts(projection.getFacts()); result.setEvidence(projection.getEvidence());
            result.setAvailable(!projection.getFacts().isEmpty());
            if (!result.isAvailable()) result.setNote("图谱未找到可引用的明确关系，本次使用 RAG");
        } catch (RuntimeException e) { result.setNote("图谱服务暂不可用，本次使用 RAG"); }
        return result;
    }

    private GraphStore.Snapshot visibleSnapshot(long ownerId) {
        Set<Long> visible = documents.selectByOwner(ownerId).stream().filter(d -> "READY".equals(d.getStatus()))
                .map(RagDocument::getId).collect(Collectors.toSet());
        visible.removeAll(jobs.pendingIds(ownerId));
        if (visible.isEmpty()) return new GraphStore.Snapshot();
        GraphStore.Snapshot snapshot = store.loadSnapshot(ownerId, Math.max(1, properties.getMaxEdgesPerView()));
        snapshot.getMentions().removeIf(m -> !visible.contains(m.getDocId()));
        Set<String> ids = snapshot.getMentions().stream().map(GraphStore.MentionRow::getEntityId).collect(Collectors.toSet());
        snapshot.getEntities().removeIf(e -> !ids.contains(e.getId()));
        snapshot.getRelations().removeIf(r -> !visible.contains(r.getDocId())
                || !ids.contains(r.getSource()) || !ids.contains(r.getTarget()));
        return snapshot;
    }

    private GraphTraversal.Projection project(GraphStore.Snapshot snapshot, String query, boolean question, int depth) {
        return GraphTraversal.project(snapshot, query, question, depth, properties.getMaxNodesPerView(),
                properties.getMaxEdgesPerView(), properties.getMaxFacts());
    }

    private int safeDepth(int requested) {
        return Math.max(1, Math.min(Math.min(3, Math.max(1, properties.getMaxDepth())),
                requested <= 0 ? properties.getDefaultDepth() : requested));
    }

    @Data
    public static class GraphContext {
        private boolean available;
        private String note = "";
        private List<String> seeds = new ArrayList<>();
        private List<String> facts = new ArrayList<>();
        private List<Map<String, Object>> evidence = new ArrayList<>();
        private Map<String, Object> view = new LinkedHashMap<>();
        private int nodes;
        private int links;
    }
}
