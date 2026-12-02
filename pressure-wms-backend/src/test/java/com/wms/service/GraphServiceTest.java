package com.wms.service;

import com.wms.entity.RagDocument;
import com.wms.graph.*;
import com.wms.mapper.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class GraphServiceTest {
    private final GraphStore store = mock(GraphStore.class);
    private final RagDocumentMapper docs = mock(RagDocumentMapper.class);
    private final GraphSyncJobMapper jobs = mock(GraphSyncJobMapper.class);
    private final GraphProperties properties = new GraphProperties();
    private final GraphService service = new GraphService(store, new KnowledgeExtractor(), docs, properties, jobs);

    @Test void pendingVersionsAreHiddenUntilFullySynced() {
        visibleDocument(); when(jobs.pendingIds(7L)).thenReturn(List.of(9L));
        assertFalse(service.context(7L, "库管员").isAvailable());
        verifyNoInteractions(store);
    }
    @Test void deletedAndForeignDocumentEvidenceCannotEscape() {
        when(docs.selectByOwner(7L)).thenReturn(List.of());
        assertTrue(((List<?>) service.subgraph(7L, "", 2).get("nodes")).isEmpty());
        verifyNoInteractions(store);
    }
    @Test void readyOwnedDocumentCanBeRetrievedWithStructuredEvidence() {
        visibleDocument(); when(store.loadSnapshot(7L, 1500)).thenReturn(GraphTraversalTest.sample());
        GraphService.GraphContext result = service.context(7L, "库管员负责什么");
        assertTrue(result.isAvailable()); assertEquals(2, result.getEvidence().size());
        verify(store).loadSnapshot(7L, 1500);
    }
    @Test void storageFailureDoesNotExposeServerMessages() {
        visibleDocument(); when(store.loadSnapshot(anyLong(), anyInt())).thenThrow(new IllegalStateException("secret"));
        GraphService.GraphContext result = service.context(7L, "库管员");
        assertFalse(result.isAvailable()); assertFalse(result.getNote().contains("secret"));
    }
    @Test void disabledFeatureDoesNotContactGraphDatabase() {
        properties.setEnabled(false);
        assertFalse(service.context(7L, "库管员").isAvailable());
        assertFalse(service.syncDocument(7L, 9L, "规范.txt", "库管员审核入库单"));
        verifyNoInteractions(store);
    }
    private void visibleDocument() {
        RagDocument document = new RagDocument(); document.setId(9L); document.setOwnerUserId(7L); document.setStatus("READY");
        when(docs.selectByOwner(7L)).thenReturn(List.of(document));
    }
}
