package com.wms.service;

import com.wms.entity.RagDocument;
import com.wms.graph.*;
import com.wms.mapper.*;
import org.junit.jupiter.api.*;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.*;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

class GraphSyncServiceTest {
    private final GraphSyncJobMapper jobs = mock(GraphSyncJobMapper.class);
    private final RagDocumentMapper docs = mock(RagDocumentMapper.class);
    private final GraphService graphs = mock(GraphService.class);
    private final GraphStore store = mock(GraphStore.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private GraphSyncService service;
    @BeforeEach void setup() {
        when(transactions.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        service = new GraphSyncService(jobs, docs, graphs, store, new GraphProperties(), transactions);
    }
    @AfterEach void cleanup() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) TransactionSynchronizationManager.clearSynchronization();
    }
    @Test void indexDoesNotRunBeforeSourceTransactionCommits() {
        TransactionSynchronizationManager.initSynchronization();
        job(); source();
        service.enqueue(7, 9);
        verify(jobs).enqueue(7, 9); verifyNoInteractions(graphs);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(graphs).syncDocument(7, 9, "规范.txt", "最新正文");
        verify(jobs).complete(7, 9, 2);
    }
    @Test void rolledBackSourceDoesNotRunIndexCallback() {
        TransactionSynchronizationManager.initSynchronization();
        service.enqueue(7, 9);
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));
        verifyNoInteractions(graphs); verify(jobs, never()).lock(anyLong(), anyLong());
    }
    @Test void failedReplacementRemainsPendingAndLaterRecovers() {
        job(); source(); when(graphs.syncDocument(7, 9, "规范.txt", "最新正文")).thenReturn(false, true);
        assertFalse(service.process(7, 9)); verify(jobs).failed(7, 9, 5);
        verify(jobs, never()).complete(anyLong(), anyLong(), anyLong());
        assertTrue(service.process(7, 9)); verify(jobs).complete(7, 9, 2);
    }
    @Test void deletionIsDurableAndCannotBecomeReplacement() {
        job(); doThrow(new IllegalStateException("offline")).doNothing().when(graphs).deleteDocument(7, 9);
        assertFalse(service.process(7, 9)); assertTrue(service.process(7, 9));
        verify(graphs, times(2)).deleteDocument(7, 9);
        verify(graphs, never()).syncDocument(anyLong(), anyLong(), anyString(), anyString());
    }
    @Test void completedVersionIsNotReplayed() {
        GraphSyncJob job = job(); job.setSyncedVersion(2);
        assertTrue(service.process(7, 9)); verifyNoInteractions(graphs, docs);
    }
    @Test void workerReadsCurrentTextInsteadOfOldEventPayload() {
        job(); source(); service.process(7, 9);
        verify(docs).selectFileByIdAndOwner(9L, 7L);
        verify(jobs).lock(7, 9);
    }
    private GraphSyncJob job() {
        GraphSyncJob job = new GraphSyncJob(); job.setOwnerUserId(7L); job.setDocumentId(9L); job.setRequestedVersion(2);
        when(jobs.lock(7, 9)).thenReturn(job); return job;
    }
    private void source() {
        RagDocument source = new RagDocument(); source.setFilename("规范.txt"); source.setStatus("READY"); source.setTextContent("最新正文");
        when(docs.selectFileByIdAndOwner(9L, 7L)).thenReturn(source);
        when(graphs.syncDocument(7, 9, "规范.txt", "最新正文")).thenReturn(true);
    }
}
