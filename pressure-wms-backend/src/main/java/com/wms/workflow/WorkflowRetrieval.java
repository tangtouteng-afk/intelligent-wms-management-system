package com.wms.workflow;

import com.wms.rag.EmbeddingEngine;
import com.wms.rag.RagProperties;
import com.wms.rag.VectorCodec;
import com.wms.rag.VectorStore;
import com.wms.service.GraphService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** 工作流双路检索、失败降级与检索节点轨迹。 */
@Log4j2
@RequiredArgsConstructor
public final class WorkflowRetrieval {
    private static final ExecutorService BRANCH_POOL = Executors.newFixedThreadPool(4, runnable -> {
        Thread thread = new Thread(runnable, "wms-workflow-branch");
        thread.setDaemon(true);
        return thread;
    });
    private final VectorStore vectorStore;
    private final EmbeddingEngine embeddingEngine;
    private final GraphService graphService;
    private final RagProperties ragProps;

    public Result retrieve(Long userId, String text, String route, WorkflowTrace trace) {
        Branches result = retrieveBranches(userId, text, route);
        applyFallback(userId, text, route, result);
        recordRetrieval(trace, route, result);
        return new Result(result.hits, result.graph, result.actualMode, result.degrade);
    }

    private Branches retrieveBranches(Long userId, String text, String route) {
        Branches result = new Branches();
        // ③④ 并行检索分支
        final String branchRoute = route;
        Future<List<VectorStore.Hit>> vectorFuture = BRANCH_POOL.submit(() -> {
            long begin = System.nanoTime();
            try {
                return "graph".equals(branchRoute)
                        ? new ArrayList<VectorStore.Hit>() : search(userId, text);
            } finally {
                result.vectorCost[0] = elapsed(begin);
            }
        });
        Future<GraphService.GraphContext> graphFuture = BRANCH_POOL.submit(() -> {
            long begin = System.nanoTime();
            try {
                return "rag".equals(branchRoute) ? null : graphService.context(userId, text);
            } finally {
                result.graphCost[0] = elapsed(begin);
            }
        });

        try {
            result.hits = vectorFuture.get(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            vectorFuture.cancel(true);
            graphFuture.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("工作流已中断", e);
        } catch (Exception e) {
            vectorFuture.cancel(true);
            result.vectorError = String.valueOf(e.getMessage());
            result.hits = new ArrayList<>();
            log.warn("工作流向量检索分支失败：{}", result.vectorError);
        }
        try {
            result.graph = graphFuture.get(30, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            graphFuture.cancel(true);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("工作流已中断", e);
        } catch (Exception e) {
            graphFuture.cancel(true);
            result.graphError = String.valueOf(e.getMessage());
            result.graph = null;
            log.warn("工作流图谱检索分支失败：{}", result.graphError);
        }

        return result;
    }

    private void applyFallback(Long userId, String text, String route, Branches result) {
        // 图谱不可用时按 ChatService 同样的规则降级
        result.actualMode = route;

        if (!"rag".equals(route) && (result.graph == null || !result.graph.isAvailable())) {
            if (result.graph == null) {
                result.graph = new GraphService.GraphContext();
                result.graph.setNote("图谱检索异常，本次退化为纯 RAG 检索");
            }
            result.degrade.append(result.graph.getNote() == null ? "图谱不可用" : result.graph.getNote());
            result.actualMode = "rag";
            if ("graph".equals(route)) {
                long fallbackBegin = System.nanoTime();
                try {
                    result.hits = search(userId, text);
                } catch (RuntimeException e) {
                    result.vectorError = e.getMessage();
                }
                result.vectorCost[0] = elapsed(fallbackBegin);
            }
        }
        if (result.vectorError != null) {
            if (result.degrade.length() > 0) {
                result.degrade.append("；");
            }
            result.degrade.append("向量检索异常，已按空结果继续");
        }
        if (result.graphError != null) {
            if (result.degrade.length() > 0) {
                result.degrade.append("；");
            }
            result.degrade.append("图谱检索异常，已按无图谱事实继续");
        }

    }

    private void recordRetrieval(WorkflowTrace trace, String route, Branches result) {
        Map<String, Object> vectorDetails = new LinkedHashMap<>();
        vectorDetails.put("hits", result.hits.size());
        vectorDetails.put("topK", ragProps.getTopK());
        vectorDetails.put("minScore", ragProps.getMinScore());
        if (result.vectorError != null) {
            vectorDetails.put("error", result.vectorError);
        }
        boolean vectorSkipped = "graph".equals(route) && !"rag".equals(result.actualMode);
        trace.record("vector", "私有向量检索", "retrieval",
                result.vectorError != null ? "failed" : (vectorSkipped ? "skipped" : "success"),
                result.vectorCost[0], vectorSkipped ? "条件路由跳过向量分支"
                        : "命中 " + result.hits.size() + " 个分块（仅当前用户）", vectorDetails);

        Map<String, Object> graphDetails = new LinkedHashMap<>();
        graphDetails.put("available", result.graph != null && result.graph.isAvailable());
        graphDetails.put("facts", result.graph == null ? 0 : result.graph.getFacts().size());
        graphDetails.put("nodes", result.graph == null ? 0 : result.graph.getNodes());
        graphDetails.put("links", result.graph == null ? 0 : result.graph.getLinks());
        if (result.graphError != null) {
            graphDetails.put("error", result.graphError);
        }
        boolean graphSkipped = "rag".equals(route);
        trace.record("graph", "图谱事实检索", "graph",
                result.graphError != null ? "failed" : (graphSkipped ? "skipped" : (result.graph != null && result.graph.isAvailable() ? "success" : "degraded")),
                result.graphCost[0], graphSkipped ? "条件路由跳过图谱分支"
                        : "得到 " + (result.graph == null ? 0 : result.graph.getFacts().size()) + " 条关系事实", graphDetails);

    }

    private List<VectorStore.Hit> search(Long userId, String text) {
        float[] query = VectorCodec.normalize(embeddingEngine.embed(text));
        return vectorStore.search(userId, query, text, ragProps.getTopK(), ragProps.getMinScore());
    }

    private static long elapsed(long beginNanos) {
        return (System.nanoTime() - beginNanos) / 1_000_000L;
    }

    public record Result(List<VectorStore.Hit> hits, GraphService.GraphContext graph,
                         String actualMode, StringBuilder degrade) { }

    private static final class Branches {
        private final long[] vectorCost = {0};
        private final long[] graphCost = {0};
        private List<VectorStore.Hit> hits;
        private GraphService.GraphContext graph;
        private String vectorError;
        private String graphError;
        private String actualMode;
        private final StringBuilder degrade = new StringBuilder();
    }
}
