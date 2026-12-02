package com.wms.service;

import com.wms.rag.ChatModel;
import com.wms.rag.EmbeddingEngine;
import com.wms.rag.RagProperties;
import com.wms.rag.VectorStore;
import com.wms.workflow.DifyWorkflowClient;
import com.wms.workflow.WorkflowProperties;
import com.wms.workflow.WorkflowTrace;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class WorkflowRefactorTest {
    private final VectorStore vectors = mock(VectorStore.class);
    private final EmbeddingEngine embedding = mock(EmbeddingEngine.class);
    private final ChatModel model = mock(ChatModel.class);
    private final GraphService graphs = mock(GraphService.class);
    private final ChatHistoryService history = mock(ChatHistoryService.class);
    private final DifyWorkflowClient dify = mock(DifyWorkflowClient.class);
    private final RagProperties props = new RagProperties();

    private WorkflowService service() {
        return new WorkflowService(vectors, embedding, model, graphs, history,
                props, new WorkflowProperties(), dify);
    }

    private void stubVectors() {
        when(embedding.embed(anyString())).thenReturn(new float[]{1, 0});
        when(vectors.search(eq(7L), any(), anyString(), anyInt(), anyDouble())).thenReturn(List.of(
                new VectorStore.Hit(1L, "低相关", 0, "A", .5),
                new VectorStore.Hit(2L, "高相关", 0, "B", .9)));
    }

    @Test
    void ragKeepsRankingCitationWarningsAndAllNineStepsWithoutGraphLookup() {
        props.setTopK(1);
        stubVectors();
        when(model.chat(anyString(), anyString())).thenReturn("回答 [2]");
        Map<String, Object> result = service().run(7L, "session", "  库存查询  ", "rag");
        assertEquals("rag", result.get("mode"));
        assertEquals(1, result.get("retrieved"));
        assertTrue(result.get("sources").toString().contains("高相关"));
        List<WorkflowTrace.Step> steps = steps(result);
        assertEquals(List.of("start", "intent", "vector", "graph", "rerank", "prompt", "llm", "verify", "persist"),
                steps.stream().map(WorkflowTrace.Step::getId).toList());
        assertEquals("skipped", steps.get(3).getStatus());
        assertEquals("warning", steps.get(7).getStatus());
        verify(graphs, never()).context(anyLong(), anyString());
        verify(history).saveExchange(7L, "session", "库存查询", result);
    }

    @Test
    void availableGraphSkipsVectorsAndKeepsGraphCitations() {
        GraphService.GraphContext graph = new GraphService.GraphContext();
        graph.setAvailable(true);
        graph.setFacts(List.of("A关联B", "A关联B", " "));
        when(graphs.context(7L, "关系")).thenReturn(graph);
        when(model.chat(anyString(), anyString())).thenReturn("关联 [1]");
        Map<String, Object> result = service().run(7L, "s", "关系", "graph");
        assertEquals("graph", result.get("mode"));
        assertEquals(0, result.get("retrieved"));
        assertEquals(List.of("A关联B"), graph.getFacts());
        assertEquals("skipped", steps(result).get(2).getStatus());
        assertEquals("success", steps(result).get(7).getStatus());
        verifyNoInteractions(vectors);
        verify(embedding, never()).embed(anyString());
    }

    @Test
    void difyFailureFallsBackToLocalModelAndPersistsDegradation() {
        stubVectors();
        when(dify.configured()).thenReturn(true);
        when(dify.generate(anyString(), anyString(), eq("问题"), eq("rag"), eq(7L)))
                .thenThrow(new IllegalStateException("offline"));
        when(model.chat(anyString(), anyString())).thenReturn("本地回答 [1]");
        Map<String, Object> result = service().run(7L, "s", "问题", "rag");
        assertEquals("本地回答 [1]", result.get("answer"));
        assertTrue(result.get("degradeNote").toString().contains("Dify"));
        assertEquals("degraded", steps(result).get(6).getStatus());
        assertEquals("deepseek-local-fallback", steps(result).get(6).getDetails().get("engine"));
        verify(history).saveExchange(7L, "s", "问题", result);
    }

    @Test
    void vectorFailureStillGeneratesAndPersistsWithAnEmptyRetrieval() {
        when(embedding.embed(anyString())).thenThrow(new IllegalStateException("offline"));
        when(model.chat(anyString(), anyString())).thenReturn(null);
        Map<String, Object> result = service().run(7L, "s", "问题", "rag");
        assertEquals("", result.get("answer"));
        assertEquals(0, result.get("retrieved"));
        assertEquals("failed", steps(result).get(2).getStatus());
        assertTrue(result.containsKey("degradeNote"));
        verify(history).saveExchange(7L, "s", "问题", result);
    }

    @SuppressWarnings("unchecked")
    private List<WorkflowTrace.Step> steps(Map<String, Object> result) {
        return (List<WorkflowTrace.Step>) ((Map<?, ?>) result.get("workflow")).get("steps");
    }
}
