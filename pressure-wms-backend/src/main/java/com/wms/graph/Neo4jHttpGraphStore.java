package com.wms.graph;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.*;

/** Neo4j 5.26 适配器。文档替换是一个事务，Cypher 全部参数化且带 owner。 */
public class Neo4jHttpGraphStore implements GraphStore {
    private final GraphProperties properties;
    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient client;
    private volatile boolean schemaReady;
    private volatile String health = "尚未连接";

    public Neo4jHttpGraphStore(GraphProperties properties) {
        this.properties = properties;
        this.client = HttpClient.newBuilder().connectTimeout(timeout()).build();
    }

    public String mode() { return "neo4j-http-v2"; }

    public boolean available() {
        if (!properties.isEnabled()) { health = "图谱功能已关闭"; return false; }
        try {
            execute(List.of(statement("RETURN 1", Map.of())));
            health = "已连接";
            return true;
        } catch (RuntimeException e) {
            health = e.getMessage();
            return false;
        }
    }

    public Map<String, Object> details() {
        // Never return URL credentials, authorization headers, or server error bodies.
        return Map.of("mode", mode(), "modelVersion", 2, "note", health);
    }

    public void replaceDocument(long ownerId, long docId, String filename, GraphData graph) {
        ensureSchema();
        Map<String, Object> p = parameters(ownerId, docId);
        p.put("filename", filename == null ? "未命名" : filename);
        p.put("docUid", ownerId + ":" + docId);
        p.put("truncated", graph.isTruncated());
        List<Map<String, Object>> entities = new ArrayList<>(), relations = new ArrayList<>();
        Map<String, String> ids = new HashMap<>();
        for (GraphData.Entity entity : graph.getEntities()) {
            String uid = ownerId + ":" + digest(entity.getType() + "\u0000" + entity.getName());
            ids.put(entity.getName(), uid);
            entities.add(Map.of("uid", uid, "name", entity.getName(), "type", entity.getType(), "count", entity.getCount()));
        }
        for (GraphData.Relation relation : graph.getRelations()) {
            if (!ids.containsKey(relation.getSource()) || !ids.containsKey(relation.getTarget())) continue;
            relations.add(Map.of("source", ids.get(relation.getSource()), "target", ids.get(relation.getTarget()),
                    "key", digest(relation.getSource() + "\u0000" + relation.getType() + "\u0000" + relation.getTarget()),
                    "type", relation.getType(), "weight", relation.getWeight(), "evidence", relation.getEvidence()));
        }
        p.put("entities", entities);
        p.put("relations", relations);
        execute(List.of(
                statement("MATCH ()-[r:WMS_FACT {owner:$owner,docId:$docId}]->() DELETE r", p),
                statement("MATCH (d:WmsGraphDocument {owner:$owner,docId:$docId})-[r:WMS_MENTIONS]->() DELETE r", p),
                statement("MERGE (d:WmsGraphDocument {uid:$docUid}) SET d.owner=$owner,d.docId=$docId,"
                        + "d.filename=$filename,d.updatedAt=datetime(),d.truncated=$truncated", p),
                statement("UNWIND $entities AS x MERGE (e:WmsGraphEntity {uid:x.uid}) "
                        + "SET e.owner=$owner,e.name=x.name,e.type=x.type WITH e,x "
                        + "MATCH (d:WmsGraphDocument {uid:$docUid,owner:$owner}) "
                        + "MERGE (d)-[m:WMS_MENTIONS]->(e) SET m.owner=$owner,m.docId=$docId,m.count=x.count", p),
                statement("UNWIND $relations AS x MATCH (a:WmsGraphEntity {uid:x.source,owner:$owner}),"
                        + "(b:WmsGraphEntity {uid:x.target,owner:$owner}) "
                        + "MERGE (a)-[r:WMS_FACT {owner:$owner,docId:$docId,key:x.key}]->(b) "
                        + "SET r.type=x.type,r.weight=x.weight,r.evidence=x.evidence", p),
                statement(orphanCleanup(), p)));
    }

    public void deleteDocument(long ownerId, long docId) {
        Map<String, Object> p = parameters(ownerId, docId);
        execute(List.of(
                statement("MATCH ()-[r:WMS_FACT {owner:$owner,docId:$docId}]->() DELETE r", p),
                statement("MATCH (d:WmsGraphDocument {owner:$owner,docId:$docId}) DETACH DELETE d", p),
                statement(orphanCleanup(), p)));
    }

    private static String orphanCleanup() {
        return "MATCH (e:WmsGraphEntity {owner:$owner}) WHERE NOT EXISTS { "
                + "MATCH (:WmsGraphDocument {owner:$owner})-[:WMS_MENTIONS]->(e) } DETACH DELETE e";
    }

    public Snapshot loadSnapshot(long ownerId, int requestedLimit) {
        int limit = Math.max(1, Math.min(10000, requestedLimit));
        Map<String, Object> p = Map.of("owner", ownerId, "limit", limit + 1, "entityLimit", limit * 2 + 1);
        JsonNode results = execute(List.of(
                statement("MATCH (e:WmsGraphEntity {owner:$owner}) RETURN e.uid,e.name,e.type ORDER BY e.uid LIMIT $entityLimit", p),
                statement("MATCH (a:WmsGraphEntity {owner:$owner})-[r:WMS_FACT {owner:$owner}]->"
                        + "(b:WmsGraphEntity {owner:$owner}) RETURN a.uid,b.uid,r.type,r.weight,r.docId,r.evidence "
                        + "ORDER BY r.weight DESC,r.docId,a.uid,b.uid,r.type LIMIT $limit", p),
                statement("MATCH (d:WmsGraphDocument {owner:$owner})-[:WMS_MENTIONS]->(e:WmsGraphEntity {owner:$owner}) "
                        + "RETURN d.docId,d.filename,e.uid,d.truncated ORDER BY d.docId,e.uid LIMIT $entityLimit", p)));
        Snapshot snapshot = new Snapshot();
        for (JsonNode row : rows(results, 0)) {
            EntityRow e = new EntityRow();
            e.setId(row.get(0).asText()); e.setName(row.get(1).asText()); e.setType(row.get(2).asText());
            snapshot.getEntities().add(e);
        }
        for (JsonNode row : rows(results, 1)) {
            RelRow r = new RelRow();
            r.setSource(row.get(0).asText()); r.setTarget(row.get(1).asText()); r.setType(row.get(2).asText());
            r.setWeight(row.get(3).asInt(1)); r.setDocId(row.get(4).asLong()); r.setEvidence(row.get(5).asText(""));
            snapshot.getRelations().add(r);
        }
        for (JsonNode row : rows(results, 2)) {
            MentionRow m = new MentionRow();
            m.setDocId(row.get(0).asLong()); m.setFilename(row.get(1).asText()); m.setEntityId(row.get(2).asText());
            snapshot.getMentions().add(m);
            if (row.get(3).asBoolean()) snapshot.setTruncated(true);
        }
        boolean entitiesTruncated = trim(snapshot.getEntities(), limit * 2);
        boolean relationsTruncated = trim(snapshot.getRelations(), limit);
        boolean mentionsTruncated = trim(snapshot.getMentions(), limit * 2);
        snapshot.setTruncated(snapshot.isTruncated() || entitiesTruncated || relationsTruncated || mentionsTruncated);
        return snapshot;
    }

    public Map<String, Object> stats(long ownerId) {
        JsonNode results = execute(List.of(
                statement("MATCH (e:WmsGraphEntity {owner:$owner}) RETURN count(e)", Map.of("owner", ownerId)),
                statement("MATCH ()-[r:WMS_FACT {owner:$owner}]->() RETURN count(r)", Map.of("owner", ownerId)),
                statement("MATCH (d:WmsGraphDocument {owner:$owner}) RETURN count(d)", Map.of("owner", ownerId))));
        return Map.of("entities", rows(results, 0).get(0).get(0).asLong(),
                "relations", rows(results, 1).get(0).get(0).asLong(), "documents", rows(results, 2).get(0).get(0).asLong());
    }

    private synchronized void ensureSchema() {
        if (schemaReady) return;
        execute(List.of(statement("CREATE CONSTRAINT wms_graph_entity_v2 IF NOT EXISTS "
                        + "FOR (e:WmsGraphEntity) REQUIRE e.uid IS UNIQUE", Map.of()),
                statement("CREATE CONSTRAINT wms_graph_document_v2 IF NOT EXISTS "
                        + "FOR (d:WmsGraphDocument) REQUIRE d.uid IS UNIQUE", Map.of())));
        schemaReady = true;
    }

    private JsonNode execute(List<Map<String, Object>> statements) {
        if (!properties.isEnabled()) throw new IllegalStateException("图谱功能已关闭");
        GraphProperties.Neo4j config = properties.getNeo4j();
        try {
            URI base = URI.create(config.getHttpUrl());
            if (base.getUserInfo() != null || base.getQuery() != null || base.getFragment() != null
                    || !("http".equals(base.getScheme()) || "https".equals(base.getScheme()))
                    || !config.getDatabase().matches("[A-Za-z0-9.-]+")) {
                throw new IllegalArgumentException("invalid configuration");
            }
            String address = config.getHttpUrl().replaceAll("/+$", "") + "/db/" + config.getDatabase() + "/tx/commit";
            String basic = Base64.getEncoder().encodeToString((config.getUsername() + ":" + config.getPassword())
                    .getBytes(StandardCharsets.UTF_8));
            HttpRequest request = HttpRequest.newBuilder(URI.create(address)).timeout(timeout())
                    .header("Authorization", "Basic " + basic).header("Content-Type", "application/json")
                    .header("Accept", "application/json").POST(HttpRequest.BodyPublishers.ofString(
                            json.writeValueAsString(Map.of("statements", statements)))).build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() != 200) throw new IllegalStateException("Neo4j 请求失败（HTTP " + response.statusCode() + "）");
            JsonNode body = json.readTree(response.body());
            if (!body.path("errors").isArray() || !body.path("results").isArray()) {
                throw new IllegalStateException("Neo4j 响应格式无效");
            }
            if (!body.path("errors").isEmpty()) throw new IllegalStateException("Neo4j 事务执行失败，请检查服务端日志");
            return body.get("results");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Neo4j 请求已中断");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("Neo4j 连接或配置异常，请检查图数据库服务");
        }
    }

    private Duration timeout() { return Duration.ofMillis(Math.max(200, properties.getNeo4j().getTimeoutMs())); }
    private static Map<String, Object> parameters(long owner, long doc) { return new HashMap<>(Map.of("owner", owner, "docId", doc)); }
    private static Map<String, Object> statement(String cypher, Map<String, Object> parameters) {
        return Map.of("statement", cypher, "parameters", parameters, "resultDataContents", List.of("row"));
    }
    private static List<JsonNode> rows(JsonNode results, int index) {
        List<JsonNode> rows = new ArrayList<>();
        for (JsonNode item : results.path(index).path("data")) rows.add(item.path("row"));
        return rows;
    }
    private static boolean trim(List<?> items, int limit) {
        boolean truncated = items.size() > limit;
        if (truncated) items.subList(limit, items.size()).clear();
        return truncated;
    }
    private static String digest(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception e) { throw new IllegalStateException("SHA-256 unavailable", e); }
    }
}
