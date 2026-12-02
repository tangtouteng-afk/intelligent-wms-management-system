package com.wms.graph;

import lombok.Data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 图数据库抽象层（阶段2 任务3）。
 *
 * <p>默认实现 {@link Neo4jHttpGraphStore}：走 Neo4j 的 HTTP 事务接口，不引入新依赖，
 * 也不需要 Bolt 驱动的版本兼容。换成 NebulaGraph / JanusGraph 时只改这一层。</p>
 *
 * <p>所有方法都必须带 ownerId：节点与关系都写了 owner 属性，查询侧强制过滤，
 * 保证不同用户的图谱互不可见（与任务2的向量库隔离口径一致）。</p>
 */
public interface GraphStore {

    String mode();

    /** 是否可用（连不上 Neo4j 时返回 false，调用方降级为纯 RAG） */
    boolean available();

    Map<String, Object> details();

    /** 整篇重建：先清掉该文档的旧关系，再写入新实体与关系（实时更新） */
    void replaceDocument(long ownerId, long docId, String filename, GraphData data);

    void deleteDocument(long ownerId, long docId);

    /** 拉取该用户的全量图（有上限），子图检索在内存里做 BFS，避免变长 Cypher 参数限制 */
    Snapshot loadSnapshot(long ownerId, int limit);

    Map<String, Object> stats(long ownerId);

    @Data
    class Snapshot {
        private boolean truncated;
        private final List<EntityRow> entities = new ArrayList<EntityRow>();
        private final List<RelRow> relations = new ArrayList<RelRow>();
        private final List<MentionRow> mentions = new ArrayList<MentionRow>();

        public boolean isEmpty() {
            return entities.isEmpty();
        }

        public Map<String, String> docNames() {
            Map<String, String> map = new LinkedHashMap<String, String>();
            for (MentionRow mention : mentions) {
                if (mention.getDocId() != null) {
                    map.put(String.valueOf(mention.getDocId()), mention.getFilename());
                }
            }
            return map;
        }
    }

    @Data
    class EntityRow {
        private String id;
        private String name;
        private String type;
    }

    @Data
    class RelRow {
        private String source;
        private String target;
        private String type;
        private int weight;
        private Long docId;
        private String evidence;
    }

    @Data
    class MentionRow {
        private Long docId;
        private String filename;
        private String entityId;
    }
}
