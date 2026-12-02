package com.wms.service;

import com.wms.entity.RagDocument;
import com.wms.graph.GraphProperties;
import com.wms.graph.GraphStore;
import com.wms.graph.GraphSyncJob;
import com.wms.mapper.GraphSyncJobMapper;
import com.wms.mapper.RagDocumentMapper;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.*;
import java.util.*;

/** MySQL 持久化同步队列：提交后立即尝试，失败与进程重启后仍可恢复。 */
@Service
@Log4j2
public class GraphSyncService {
    private final GraphSyncJobMapper jobs;
    private final RagDocumentMapper documents;
    private final GraphService graphs;
    private final GraphStore store;
    private final GraphProperties properties;
    private final TransactionTemplate transaction;

    public GraphSyncService(GraphSyncJobMapper jobs, RagDocumentMapper documents, GraphService graphs,
                            GraphStore store, GraphProperties properties, PlatformTransactionManager transactions) {
        this.jobs = jobs; this.documents = documents; this.graphs = graphs;
        this.store = store; this.properties = properties;
        transaction = new TransactionTemplate(transactions);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void enqueue(long owner, long doc) {
        // This write participates in the caller's document transaction, even when graph is disabled.
        jobs.enqueue(owner, doc);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override public void afterCommit() { process(owner, doc); }
            });
        } else process(owner, doc);
    }

    public boolean process(long owner, long doc) {
        if (!properties.isEnabled()) return false;
        try {
            return Boolean.TRUE.equals(transaction.execute(status -> {
                GraphSyncJob job = jobs.lock(owner, doc);
                if (job == null || job.getRequestedVersion() <= job.getSyncedVersion()) return true;
                try {
                    RagDocument source = documents.selectFileByIdAndOwner(doc, owner);
                    if (source == null) graphs.deleteDocument(owner, doc);
                    else if (!graphs.syncDocument(owner, doc, source.getFilename(),
                            "READY".equals(source.getStatus()) ? source.getTextContent() : "")) {
                        throw new IllegalStateException("index pending");
                    }
                    jobs.complete(owner, doc, job.getRequestedVersion());
                    return true;
                } catch (RuntimeException failure) {
                    int delay = Math.min(300, 5 * (1 << Math.min(6, job.getAttempts())));
                    jobs.failed(owner, doc, delay);
                    return false;
                }
            }));
        } catch (RuntimeException failure) {
            log.warn("图谱任务保留待重试 owner={}, doc={}", owner, doc);
            return false;
        }
    }

    @Scheduled(fixedDelayString = "${graph.sync-interval-ms:15000}", initialDelay = 15000)
    public void retryPending() {
        if (!properties.isEnabled()) return;
        try {
            for (GraphSyncJob job : jobs.due()) process(job.getOwnerUserId(), job.getDocumentId());
        } catch (RuntimeException failure) { log.warn("图谱同步队列暂不可用，将在下一周期重试"); }
    }

    public Map<String, Object> state(long owner) {
        List<Map<String, Object>> items = new ArrayList<>();
        for (GraphSyncJob job : jobs.pending(owner)) {
            items.add(Map.of("docId", job.getDocumentId(), "requestedVersion", job.getRequestedVersion(),
                    "syncedVersion", job.getSyncedVersion(), "attempts", job.getAttempts()));
        }
        return Map.of("pendingDocuments", jobs.pendingIds(owner).size(), "items", items);
    }

    public Map<String, Object> rebuild(long owner) {
        List<RagDocument> source = documents.selectByOwner(owner);
        int synced = 0;
        for (RagDocument item : source) {
            // Persist before attempting Neo4j. A subsequent retry always reads current document content.
            transaction.executeWithoutResult(status -> jobs.enqueue(owner, item.getId()));
            if (process(owner, item.getId())) synced++;
        }
        boolean available = properties.isEnabled() && store.available();
        // Also recover durable deletions; never prune against a stale document list during concurrent uploads.
        for (GraphSyncJob pending : jobs.pending(owner)) process(owner, pending.getDocumentId());
        Map<String, Object> result = new LinkedHashMap<>(state(owner));
        result.put("available", available); result.put("documents", source.size()); result.put("synced", synced);
        boolean complete = available && ((Number) result.get("pendingDocuments")).intValue() == 0;
        result.put("note", complete ? "图谱重建完成" : "部分任务尚待同步，系统会自动重试");
        return result;
    }
}
