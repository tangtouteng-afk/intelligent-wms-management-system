package com.wms.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.wms.controller.FaceController;
import com.wms.entity.RagDocument;
import com.wms.entity.RagMessage;
import com.wms.entity.User;
import com.wms.face.FaceEngine;
import com.wms.face.FaceProperties;
import com.wms.graph.GraphProperties;
import com.wms.graph.GraphStore;
import com.wms.graph.KnowledgeExtractor;
import com.wms.mapper.RagDocumentMapper;
import com.wms.mapper.RagMessageMapper;
import com.wms.mapper.GraphSyncJobMapper;
import com.wms.mapper.UserMapper;
import com.wms.rag.ChatModel;
import com.wms.rag.EmbeddingEngine;
import com.wms.rag.RagProperties;
import com.wms.rag.TextExtractor;
import com.wms.rag.VectorStore;
import com.wms.workflow.DifyWorkflowClient;
import com.wms.workflow.WorkflowProperties;
import org.apache.shiro.subject.Subject;
import org.apache.shiro.util.ThreadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class Stage2RegressionTest {
    private final RagDocumentMapper documents = mock(RagDocumentMapper.class);
    private final VectorStore vectors = mock(VectorStore.class);
    private final EmbeddingEngine embedding = mock(EmbeddingEngine.class);
    private final ChatModel model = mock(ChatModel.class);
    private final GraphService graphs = mock(GraphService.class);
    private final GraphSyncService sync = mock(GraphSyncService.class);
    private final RagMessageMapper messages = mock(RagMessageMapper.class);
    private final ChatHistoryService history = new ChatHistoryService(messages);
    private final RagProperties props = new RagProperties();

    @AfterEach
    void cleanup() {
        ThreadContext.remove();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void invalidFaceIdMustNeverClearAllSamples() {
        Subject subject = mock(Subject.class);
        User user = new User();
        user.setUserId(7L);
        when(subject.getPrincipal()).thenReturn(user);
        ThreadContext.bind(subject);
        FaceService service = mock(FaceService.class);
        FaceController controller = new FaceController(service, mock(FaceEngine.class),
                new FaceProperties(), mock(UserMapper.class), null);
        for (Object id : Arrays.asList("invalid", -1, 0, 1.5, "9223372036854775808")) {
            assertEquals(400, controller.delete(Collections.singletonMap("id", id)).getCode());
        }
        Map<String, Object> nullId = new LinkedHashMap<>();
        nullId.put("id", null);
        assertEquals(400, controller.delete(nullId).getCode());
        assertEquals(400, controller.delete(Collections.emptyMap()).getCode());
        verifyNoInteractions(service);
        assertEquals(200, controller.delete(Collections.singletonMap("all", true)).getCode());
        verify(service).delete(7L, null);
        controller.delete(Collections.singletonMap("id", 9));
        verify(service).delete(7L, 9L);
    }

    @Test
    void excelReadsEverySheetAndKeepsRichTextIndexes() throws Exception {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("xl/sharedStrings.xml", "<sst><si><r><t>安全</t></r><r><t>库存</t></r></si><si><t>抽检5%</t></si></sst>");
        entries.put("xl/worksheets/sheet1.xml", "<worksheet><sheetData><row><c t='s'><v>0</v></c><c t='s'><v>1</v></c></row></sheetData></worksheet>");
        entries.put("xl/worksheets/sheet2.xml", "<worksheet><sheetData><row><c t='inlineStr'><is><t>出库复核</t></is></c></row></sheetData></worksheet>");
        assertEquals("安全库存\t抽检5%\n\n出库复核", TextExtractor.extract("手册.xlsx", zip(entries)));
    }

    @Test
    void malformedOfficeFileShowsParseError() {
        assertThrows(java.io.IOException.class, () -> TextExtractor.extract("broken.xlsx", new byte[]{1, 2, 3}));
    }

    @Test
    void officeXmlRejectsExternalEntities() throws Exception {
        byte[] bytes = zip(Collections.singletonMap("xl/worksheets/sheet1.xml",
                "<!DOCTYPE worksheet [<!ENTITY x SYSTEM 'file:///does-not-exist'>]><worksheet><row><c><v>&x;</v></c></row></worksheet>"));
        assertThrows(java.io.IOException.class, () -> TextExtractor.extract("unsafe.xlsx", bytes));
    }

    @Test
    void xmlKeepsSingleAndDoubleQuotedAttributeValues() throws Exception {
        String text = TextExtractor.extract("sensor.xml", "<sensor id='TR-02' limit=\"30\"/>".getBytes(StandardCharsets.UTF_8));
        assertTrue(text.contains("TR-02"));
        assertTrue(text.contains("30"));
    }

    @Test
    void renameRejectsChangingTypeWithoutReplacingBytes() {
        when(documents.selectFileByIdAndOwner(9L, 7L)).thenReturn(document("手册.txt", "原文"));
        assertThrows(IllegalArgumentException.class, () -> rag().update(7L, 9L, "手册.pdf", null, null));
        verify(documents, never()).updateByIdAndOwner(any());
        verifyNoInteractions(graphs, vectors);
    }

    @Test
    void renameQueuesGraphWithinDocumentTransaction() {
        when(documents.updateByIdAndOwner(any())).thenReturn(1);
        when(documents.selectFileByIdAndOwner(9L, 7L)).thenReturn(document("旧名.txt", "原文"));
        TransactionSynchronizationManager.initSynchronization();
        rag().update(7L, 9L, "新名.txt", null, "备注");
        verifyNoInteractions(graphs);
        verify(sync).enqueue(7L, 9L);
    }

    @Test
    void reindexReextractsStoredOriginalFile() {
        when(documents.updateByIdAndOwner(any())).thenReturn(1);
        RagDocument document = document("手册.txt", "旧解析文本");
        document.setContent("最新原文件".getBytes(StandardCharsets.UTF_8));
        when(documents.selectFileByIdAndOwner(9L, 7L)).thenReturn(document);
        when(embedding.embed(anyString())).thenReturn(new float[]{1, 0});
        rag().reindex(7L, 9L);
        assertEquals("最新原文件", document.getTextContent());
        verify(embedding).embed("最新原文件");
        verify(sync).enqueue(7L, 9L);
    }

    @Test
    void overlongDocumentMustNotSilentlyDropItsTail() {
        props.setChunkSize(80);
        props.setMaxChunksPerDoc(1);
        when(embedding.embed(anyString())).thenReturn(new float[]{1, 0});
        assertThrows(IllegalArgumentException.class, () -> rag().upload(7L, "long.txt",
                Base64.getEncoder().encodeToString("内容".repeat(100).getBytes(StandardCharsets.UTF_8)), ""));
        verifyNoInteractions(embedding, documents, vectors, graphs);
    }

    @Test
    void anotherUsersDocumentCannotBeDeleted() {
        when(documents.lockOwnedId(9L, 7L)).thenReturn(null);
        assertEquals(0, rag().delete(7L, 9L));
        verifyNoInteractions(vectors, graphs);
        verify(documents, never()).deleteByIdAndOwner(anyLong(), anyLong());
    }

    @Test
    void missingGraphEntityActuallyFallsBackToVectorSearch() {
        GraphStore store = mock(GraphStore.class);
        when(store.available()).thenReturn(true);
        when(store.loadSnapshot(anyLong(), anyInt())).thenReturn(new GraphStore.Snapshot());
        GraphService service = new GraphService(store, new KnowledgeExtractor(), documents, new GraphProperties(), mock(GraphSyncJobMapper.class));
        assertFalse(service.context(7L, "入库流程").isAvailable());
        GraphStore.Snapshot snapshot = new GraphStore.Snapshot();
        GraphStore.EntityRow entity = new GraphStore.EntityRow();
        entity.setId("e1"); entity.setName("出库"); entity.setType("流程");
        snapshot.getEntities().add(entity);
        GraphStore.MentionRow mention = new GraphStore.MentionRow();
        mention.setDocId(9L); mention.setEntityId("e1"); mention.setFilename("手册.txt");
        snapshot.getMentions().add(mention);
        RagDocument visible = document("手册.txt", "出库"); visible.setStatus("READY");
        when(documents.selectByOwner(7L)).thenReturn(Collections.singletonList(visible));
        when(store.loadSnapshot(anyLong(), anyInt())).thenReturn(snapshot);
        assertFalse(service.context(7L, "未知主题").isAvailable());
        Map<String, Object> view = service.subgraph(7L, "", 1);
        assertEquals(2, ((List<?>) view.get("nodes")).size(), "无业务连线实体及其来源文档也应可浏览");
    }

    @Test
    void graphFailureInWorkflowFallsBackAndKeepsNineSteps() {
        when(graphs.context(7L, "入库流程")).thenThrow(new IllegalStateException("offline"));
        when(embedding.embed(anyString())).thenReturn(new float[]{1, 0});
        when(vectors.search(eq(7L), any(), anyString(), anyInt(), anyDouble()))
                .thenReturn(Collections.singletonList(new VectorStore.Hit(9L, "手册.txt", 0, "先验收再入库", .9)));
        when(model.chat(anyString(), anyString())).thenReturn("先验收再入库 [1]");
        WorkflowService service = new WorkflowService(vectors, embedding, model, graphs, history,
                props, new WorkflowProperties(), mock(DifyWorkflowClient.class));
        Map<String, Object> response = service.run(7L, "session", "入库流程", "graph");
        assertEquals("rag", response.get("mode"));
        assertEquals(1, response.get("retrieved"));
        assertEquals(9, ((Map<?, ?>) response.get("workflow")).get("stepCount"));
        verify(messages, times(2)).insert(any());
    }

    @Test
    void historyRetainsGraphCitationsAndReadsOldSourceArrays() throws Exception {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("answer", "来自图谱 [1]");
        response.put("sources", Collections.emptyList());
        response.put("graph", Collections.singletonMap("facts", Collections.singletonList("入库关联验收")));
        response.put("workflow", Collections.singletonMap("stepCount", 9));
        history.saveExchange(7L, "s", "问题", response);
        ArgumentCaptor<RagMessage> captured = ArgumentCaptor.forClass(RagMessage.class);
        verify(messages, times(2)).insert(captured.capture());
        RagMessage old = new RagMessage(); old.setRole("assistant"); old.setSources("[{\"index\":1,\"filename\":\"旧手册\"}]");
        when(messages.selectBySession(7L, "s")).thenReturn(Arrays.asList(captured.getAllValues().get(1), old));
        ChatService service = new ChatService(vectors, embedding, model, messages, history, props, graphs);
        List<Map<String, Object>> result = service.history(7L, "s");
        assertEquals(response.get("graph"), result.get(0).get("graph"));
        assertEquals(response.get("workflow"), result.get(0).get("workflow"));
        assertEquals(1, ((List<?>) result.get(1).get("sources")).size());
    }

    @Test
    void sessionListUsesFirstQuestionAsTitleAndClampsLimit() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("sessionId", "s1");
        row.put("title", "  谁负责\n审核入库单？  ");
        row.put("matchSnippet", "审核由仓储主管负责");
        row.put("questionCount", 2L);
        row.put("messageCount", 4L);
        row.put("updatedTime", "2026-11-26 17:29:33");
        when(messages.selectSessions(7L, "审核", 100)).thenReturn(Collections.singletonList(row));
        ChatService service = new ChatService(vectors, embedding, model, messages, history, props, graphs);
        List<Map<String, Object>> result = service.sessions(7L, " 审核 ", 500);
        assertEquals(1, result.size());
        assertEquals("谁负责 审核入库单？", result.get(0).get("title"));
        assertEquals("审核由仓储主管负责", result.get(0).get("matchSnippet"));
        assertEquals(2, result.get(0).get("questionCount"));
        assertEquals(4, result.get(0).get("messageCount"));
        verify(messages).selectSessions(7L, "审核", 100);
        assertEquals("审核", ChatService.searchWord("审%核_"));
        assertNull(ChatService.searchWord(" %_ "));
    }

    @Test
    void staleReindexCannotReplaceCurrentChunksOrQueueGraphWork() {
        when(documents.selectFileByIdAndOwner(9L, 7L)).thenReturn(document("manual.txt", "old"));
        when(embedding.embed(anyString())).thenReturn(new float[]{1});
        assertThrows(com.wms.common.exception.BusinessException.class, () -> rag().reindex(7L, 9L));
        verifyNoInteractions(vectors, sync);
    }

    @Test
    void uploadEmbedsBeforeOpeningTransactionAndCommitsAllWritesTogether() {
        var manager = mock(org.springframework.transaction.PlatformTransactionManager.class);
        var tx = mock(org.springframework.transaction.TransactionStatus.class);
        when(manager.getTransaction(any())).thenReturn(tx);
        when(embedding.embed("manual")).thenReturn(new float[]{1});
        when(documents.insert(any())).thenAnswer(call -> {
            call.<RagDocument>getArgument(0).setId(9L);
            return 1;
        });
        var service = new RagService(documents, vectors, embedding, model, props, graphs, sync,
                new org.springframework.transaction.support.TransactionTemplate(manager));
        service.upload(7L, "manual.txt", "bWFudWFs", "");
        var order = inOrder(embedding, manager, documents, vectors, sync);
        order.verify(embedding).embed("manual");
        order.verify(manager).getTransaction(any());
        order.verify(documents).insert(any());
        order.verify(vectors).replaceDocument(eq(9L), eq(7L), anyList());
        order.verify(sync).enqueue(7L, 9L);
        order.verify(manager).commit(tx);
    }

    private RagService rag() {
        return new RagService(documents, vectors, embedding, model, props, graphs, sync,
                new org.springframework.transaction.support.TransactionTemplate(
                        mock(org.springframework.transaction.PlatformTransactionManager.class)));
    }

    private static RagDocument document(String name, String text) {
        RagDocument document = new RagDocument();
        document.setId(9L); document.setOwnerUserId(7L); document.setFilename(name);
        document.setFileType(TextExtractor.extension(name)); document.setTextContent(text);
        document.setContent(text.getBytes(StandardCharsets.UTF_8));
        return document;
    }

    private static byte[] zip(Map<String, String> entries) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(output)) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return output.toByteArray();
    }
}
