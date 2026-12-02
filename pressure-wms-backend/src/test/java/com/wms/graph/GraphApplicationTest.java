package com.wms.graph;

import com.wms.service.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.mock.mockito.SpyBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

/** Spring Boot + real MySQL + real Neo4j; all writes confined to a test schema/random owner. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "face.engine.mode=mock", "rag.embedding.mode=hash", "rag.chat.mode=mock", "graph.sync-interval-ms=600000" })
@EnabledIfEnvironmentVariable(named = "WMS_MYSQL_TEST_PASSWORD", matches = ".+")
@EnabledIfEnvironmentVariable(named = "WMS_NEO4J_TEST_PASSWORD", matches = ".+")
class GraphApplicationTest {
    @DynamicPropertySource static void properties(DynamicPropertyRegistry registry) throws Exception {
        String password = System.getenv("WMS_MYSQL_TEST_PASSWORD");
        String schema = "wms_graph_test_" + UUID.randomUUID().toString().replace("-", "");
        registry.add("spring.datasource.url", () -> "jdbc:mysql://127.0.0.1:3306/" + schema
                + "?createDatabaseIfNotExist=true&useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Shanghai");
        registry.add("spring.datasource.password", () -> password);
        registry.add("graph.neo4j.password", () -> System.getenv("WMS_NEO4J_TEST_PASSWORD"));
    }

    @Autowired RagService rag;
    @Autowired GraphService graphs;
    @Autowired GraphSyncService sync;
    @Autowired ChatService chat;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    @Autowired TestRestTemplate http;
    @SpyBean GraphStore store;
    private final long owner = 8_000_000_000_000L + new java.security.SecureRandom().nextInt(100_000_000);

    @BeforeEach void seedDocumentOwner() {
        jdbc.update("INSERT IGNORE INTO company(company_id,company_code,company_name) VALUES(1,'C','Test')");
        jdbc.update("INSERT IGNORE INTO department(dept_id,company_id,dept_code,dept_name) VALUES(1,1,'D','Test')");
        jdbc.update("INSERT INTO user(user_id,username,password,real_name,employee_no,dept_id) VALUES(?,?,'disabled','test',?,1)",
                owner, "graph" + owner, String.valueOf(owner));
    }

    @AfterEach void cleanup() {
        for (Long id : jdbc.queryForList("SELECT id FROM rag_document WHERE owner_user_id=?", Long.class, owner)) store.deleteDocument(owner, id);
        for (String table : List.of("rag_chunk", "rag_chat_message", "rag_document", "kg_sync_job")) {
            jdbc.update("DELETE FROM " + table + " WHERE owner_user_id=?", owner);
        }
    }

    @Test void documentToGraphToChatAndUpdateRenameDeleteWorkThroughSpringTransactions() {
        long id = upload("库管员审核入库单。入库单使用WMS。");
        assertEquals(0, sync.state(owner).get("pendingDocuments"));
        assertTrue(graphs.context(owner, "谁审核入库单").isAvailable());
        Map<String, Object> answer = chat.ask(owner, "integration", "谁审核入库单", "graph");
        assertEquals("graph", answer.get("mode")); assertFalse(String.valueOf(answer.get("answer")).isBlank());
        assertNull(rag.download(owner + 1, id)); assertFalse(graphs.context(owner + 1, "入库单").isAvailable());
        rag.update(owner, id, "改名.txt", null, null);
        assertTrue(graphs.context(owner, "入库单").getFacts().stream().anyMatch(f -> f.contains("改名.txt")));
        rag.update(owner, id, "新版.txt", encode("质检员不得审批出库单。"), null);
        assertFalse(graphs.context(owner, "入库单").isAvailable());
        assertTrue(graphs.context(owner, "出库单").getFacts().get(0).contains("不得审批"));
        assertEquals(1, rag.delete(owner, id));
        assertEquals(0L, ((Number) store.stats(owner).get("documents")).longValue());
        assertEquals(0, sync.state(owner).get("pendingDocuments"));
    }

    @Test void databaseRollbackCreatesNeitherDocumentNorGraphNorPendingJob() {
        new TransactionTemplate(transactions).executeWithoutResult(status -> { upload("库管员审核入库单。"); status.setRollbackOnly(); });
        assertTrue(rag.list(owner).isEmpty()); assertEquals(0, sync.state(owner).get("pendingDocuments"));
        assertTrue(store.loadSnapshot(owner, 100).isEmpty());
    }

    @Test void failedNeo4jSyncIsHiddenAndRecoversFromDurableJob() {
        doThrow(new IllegalStateException("simulated outage")).when(store).replaceDocument(eq(owner), anyLong(), anyString(), any());
        long id = upload("库管员审核入库单。");
        assertEquals(1, sync.state(owner).get("pendingDocuments"));
        assertFalse(graphs.context(owner, "入库单").isAvailable());
        doCallRealMethod().when(store).replaceDocument(eq(owner), anyLong(), anyString(), any());
        assertTrue(sync.process(owner, id)); assertTrue(graphs.context(owner, "入库单").isAvailable());
        assertEquals(0, sync.state(owner).get("pendingDocuments"));
    }

    @Test void graphEndpointsRejectUnauthenticatedHttpRequests() {
        String body = http.getForObject("/api/graph/status", String.class);
        assertTrue(body.contains("401"), body);
    }
    private long upload(String text) { return ((Number) rag.upload(owner, "规范.txt", encode(text), "integration test").get("id")).longValue(); }
    private static String encode(String text) { return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8)); }
}
