package com.wms.graph;

import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class Neo4jHttpGraphStoreTest {
    private HttpServer server;
    private GraphProperties properties;
    private String response = "{\"errors\":[],\"results\":[]}";
    private final List<JsonNode> requests = new ArrayList<>();
    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/db/neo4j/tx/commit", exchange -> {
            synchronized (requests) { requests.add(new ObjectMapper().readTree(exchange.getRequestBody())); }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start(); properties = new GraphProperties();
        properties.getNeo4j().setHttpUrl("http://127.0.0.1:" + server.getAddress().getPort());
    }
    @AfterEach void stop() { server.stop(0); }
    @Test void replacementUsesOneAtomicBatchAndParameterizedPrivateData() {
        Neo4jHttpGraphStore store = new Neo4jHttpGraphStore(properties);
        store.replaceDocument(7, 9, "x' MATCH (n) DELETE n", new KnowledgeExtractor().extract("库管员审核入库单", 100));
        assertEquals(2, requests.size(), "schema initialization and a single atomic replacement batch");
        JsonNode batch = requests.get(1).get("statements"); assertEquals(6, batch.size());
        for (JsonNode statement : batch) {
            assertEquals(7, statement.path("parameters").path("owner").asLong());
            assertFalse(statement.path("statement").asText().contains("x' MATCH"));
        }
        assertEquals("x' MATCH (n) DELETE n", batch.get(0).path("parameters").path("filename").asText());
    }
    @Test void http200CypherErrorsAreFailuresAndNeverLeakServerBody() {
        response = "{\"results\":[],\"errors\":[{\"message\":\"password-secret\"}]}";
        Neo4jHttpGraphStore store = new Neo4jHttpGraphStore(properties);
        assertFalse(store.available()); assertFalse(store.details().toString().contains("password-secret"));
        assertThrows(IllegalStateException.class, () -> store.deleteDocument(7, 9));
    }
    @Test void malformedResponseDoesNotLookHealthy() {
        response = "{}"; assertFalse(new Neo4jHttpGraphStore(properties).available());
    }
    @Test void disabledFeatureDoesNotSendRequests() {
        properties.setEnabled(false); assertFalse(new Neo4jHttpGraphStore(properties).available()); assertTrue(requests.isEmpty());
    }
}
