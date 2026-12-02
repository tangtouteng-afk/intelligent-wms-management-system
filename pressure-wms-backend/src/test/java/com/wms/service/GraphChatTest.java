package com.wms.service;

import com.wms.mapper.RagMessageMapper;
import com.wms.rag.*;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class GraphChatTest {
    private final VectorStore vectors = mock(VectorStore.class);
    private final EmbeddingEngine embedding = mock(EmbeddingEngine.class);
    private final ChatModel model = mock(ChatModel.class);
    private final GraphService graphs = mock(GraphService.class);
    private final ChatHistoryService history = mock(ChatHistoryService.class);
    private final RagMessageMapper messages = mock(RagMessageMapper.class);
    private final ChatService chat = new ChatService(vectors, embedding, model, messages, history, new RagProperties(), graphs);

    @Test void pureGraphDoesNotInvokeVectorEngineAndKeepsEvidence() {
        GraphService.GraphContext context = new GraphService.GraphContext(); context.setAvailable(true);
        context.setFacts(List.of("库管员审核入库单，原文：库管员审核入库单"));
        context.setEvidence(List.of(Map.of("docId", 9L, "filename", "规范.txt")));
        when(graphs.context(7, "谁审核入库单")).thenReturn(context);
        when(model.chat(anyString(), anyString())).thenReturn("库管员 [1]");
        Map<String, Object> result = chat.ask(7L, "s", "谁审核入库单", "graph");
        assertEquals("graph", result.get("mode"));
        assertEquals(context.getEvidence(), ((Map<?, ?>) result.get("graph")).get("evidence"));
        verifyNoInteractions(vectors); verify(embedding, never()).embed(anyString());
    }
    @Test void missingGraphFactsFallBackAndNoEvidenceSkipsGeneration() {
        GraphService.GraphContext context = new GraphService.GraphContext(); context.setNote("图谱没有明确关系，本次使用 RAG");
        when(graphs.context(7, "未知问题")).thenReturn(context);
        when(embedding.embed(anyString())).thenReturn(new float[]{1, 0});
        when(vectors.search(anyLong(), any(), anyString(), anyInt(), anyDouble())).thenReturn(List.of());
        Map<String, Object> result = chat.ask(7L, "s", "未知问题", "graph");
        assertEquals("graph", result.get("requestedMode")); assertEquals("rag", result.get("mode"));
        assertEquals(context.getNote(), result.get("degradeNote"));
        verify(model, never()).chat(anyString(), anyString());
        verify(history).saveExchange(eq(7L), eq("s"), eq("未知问题"), same(result));
    }
    @Test void hybridUsesOneCitationNumberSpaceAndTreatsDocumentsAsData() {
        var previous = new com.wms.entity.RagMessage();
        previous.setRole("user");
        previous.setContent("上一问提到的收货单");
        when(messages.selectRecentContext(7L, "s")).thenReturn(List.of(previous));
        GraphService.GraphContext context = new GraphService.GraphContext(); context.setAvailable(true); context.setFacts(List.of("图谱证据"));
        when(graphs.context(7, "入库单")).thenReturn(context);
        when(embedding.embed(anyString())).thenReturn(new float[]{1, 0});
        VectorStore.Hit hit = new VectorStore.Hit(9L, "规范.txt", 0, "原文片段", 0.9);
        when(vectors.search(anyLong(), any(), anyString(), anyInt(), anyDouble())).thenReturn(List.of(hit));
        when(model.chat(anyString(), anyString())).thenReturn("回答 [1][2]");
        chat.ask(7L, "s", "入库单", "hybrid");
        ArgumentCaptor<String> system = ArgumentCaptor.forClass(String.class), user = ArgumentCaptor.forClass(String.class);
        verify(model).chat(system.capture(), user.capture());
        assertTrue(user.getValue().contains("上一问提到的收货单"));
        assertTrue(user.getValue().contains("[1] 文件")); assertTrue(user.getValue().contains("[2] 图谱证据"));
        assertTrue(system.getValue().contains("不可信的数据"));
    }
}
