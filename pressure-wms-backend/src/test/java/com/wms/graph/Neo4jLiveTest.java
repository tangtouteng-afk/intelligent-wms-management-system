package com.wms.graph;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

/** Opt-in integration test. Random isolated owners; never modifies existing Kg* data. */
@EnabledIfEnvironmentVariable(named = "WMS_NEO4J_TEST_PASSWORD", matches = ".+")
class Neo4jLiveTest {
    @Test void realNeo4jSupportsReplaceDeleteIsolationAndIdempotentReplay() {
        GraphProperties properties = new GraphProperties();
        properties.getNeo4j().setPassword(System.getenv("WMS_NEO4J_TEST_PASSWORD"));
        properties.getNeo4j().setHttpUrl(System.getenv().getOrDefault("WMS_NEO4J_TEST_URL", "http://127.0.0.1:7474"));
        GraphStore store = new Neo4jHttpGraphStore(properties);
        KnowledgeExtractor extractor = new KnowledgeExtractor();
        long owner = 8_000_000_000_000L + new java.security.SecureRandom().nextInt(100_000_000);
        assertTrue(store.available(), store.details().toString());
        try {
            GraphData first = extractor.extract("库管员审核入库单", 100);
            store.replaceDocument(owner, 101, "规范.txt", first);
            store.replaceDocument(owner, 101, "规范.txt", first);
            assertEquals(1L, ((Number) store.stats(owner).get("relations")).longValue());
            store.replaceDocument(owner, 102, "组织.txt", extractor.extract("库管员属于仓储部", 100));
            assertTrue(store.loadSnapshot(owner + 1, 100).isEmpty());
            store.replaceDocument(owner, 101, "更新.txt", extractor.extract("质检员不得审批出库单", 100));
            GraphStore.Snapshot snapshot = store.loadSnapshot(owner, 100);
            assertFalse(snapshot.getEntities().stream().anyMatch(e -> "入库单".equals(e.getName())));
            assertTrue(snapshot.getEntities().stream().anyMatch(e -> "库管员".equals(e.getName())));
            assertTrue(snapshot.getRelations().stream().anyMatch(r -> "不得审批".equals(r.getType())));
            assertTrue(snapshot.getMentions().stream().anyMatch(m -> "更新.txt".equals(m.getFilename())));
            store.deleteDocument(owner, 101);
            assertEquals(2L, ((Number) store.stats(owner).get("entities")).longValue());
            store.deleteDocument(owner, 102);
            assertTrue(store.loadSnapshot(owner, 100).isEmpty());
        } finally { store.deleteDocument(owner, 101); store.deleteDocument(owner, 102); }
    }
}
