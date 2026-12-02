package com.wms.graph;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/** 阶段2 任务3 配置，对应 application.yml 的 graph.* */
@Data
@Component
@ConfigurationProperties(prefix = "graph")
public class GraphProperties {

    /** 关闭后不影响知识库与 RAG，只是不再同步图谱 */
    private boolean enabled = true;

    private Neo4j neo4j = new Neo4j();

    /** 单个文档最多抽取的实体数，防止超长文档把图撑爆 */
    private int maxEntitiesPerDoc = 200;

    /** 单次加载的最大关系数（子图检索在此范围内做 BFS） */
    private int maxEdgesPerView = 1500;

    /** 前端默认展开深度 */
    private int defaultDepth = 2;

    /** 允许的最大展开深度 */
    private int maxDepth = 3;

    /** 单次返回给前端的最大节点数 */
    private int maxNodesPerView = 300;

    /** GraphRAG 提示词里最多拼入的关系事实条数 */
    private int maxFacts = 12;

    @Data
    public static class Neo4j {
        /** Neo4j HTTP 接口地址（不是 Bolt 7687） */
        private String httpUrl = "http://127.0.0.1:7474";

        private String database = "neo4j";

        private String username = "neo4j";

        /** 从环境变量 NEO4J_PASSWORD / local-secrets.properties 注入，严禁写死 */
        private String password = "";

        private int timeoutMs = 8000;
    }
}
