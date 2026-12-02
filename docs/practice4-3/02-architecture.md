# 架构与详细设计

## 组件

```mermaid
flowchart TD
    UI[知识库页面] --> R[RagService / MySQL事务]
    R --> D[(rag_document 与向量)]
    R --> J[(kg_sync_job 待同步版本)]
    J --> S[GraphSyncService 提交后处理 / 定时重试]
    S --> X[KnowledgeExtractor 最长非重叠实体与句内关系]
    X --> N[Neo4jHttpGraphStore 原子替换文档子图]
    N --> G[(Neo4j WmsGraph* v2)]
    C[问答页 / 图谱页] --> F[GraphController / ChatService]
    F --> Q[GraphService + GraphTraversal]
    Q --> G
    F --> V[任务2向量检索]
    Q --> E[图谱证据与子图]
    E --> L[现有ChatModel]
    V --> L
```

## 数据模型

- `WmsGraphDocument {uid, owner, docId, filename, updatedAt}`。
- `WmsGraphEntity {uid, owner, name, type}`，uid 是 owner、类型、名称的 SHA-256；命名与旧 `Kg*` 模型隔离。
- `(document)-[WMS_MENTIONS {owner, docId, count}]->(entity)`。
- `(entity)-[WMS_FACT {owner, docId, key, type, weight, evidence}]->(entity)`。一条关系属于一份文档；同名实体可跨文档共享。
- MySQL `kg_sync_job` 的联合主键为 `(owner_user_id, document_id)`，保存请求版本、已同步版本、尝试次数和下次重试时间，不保存文件全文或凭据。删除文档后保留该行作为持久化删除任务。

## 一致性

文件修改与任务版本递增处于同一个 MySQL 事务。回滚不会留下任务，提交后通过新事务处理。工作者锁定任务行、读取文档的当前版本，并以单个 Neo4j 事务替换子图；不存在的文档执行删除。成功后推进已同步版本，失败延迟重试。重复执行幂等，进程退出后任务不丢失。

任务行锁按文档串行化。重建逐个排队，返回成功/待处理计数，不把局部失败宣称为全部成功。所有读取以当前 MySQL 文档集合和待处理任务过滤图谱，尚未同步的新版本和已删除文档不会参与问答。

这是一致性最终收敛方案，不是跨 MySQL/Neo4j 的分布式原子事务。Neo4j 已提交而 MySQL 确认失败时会重试整个幂等操作。

## 检索与证据

1. 实体以最长匹配占据文本区间，避免 `入库单` 同时生成 `入库`。
2. 关系取两个实体之间的谓词；被动语态反转方向，否定词保留。无谓词只建“共现”边。
3. 问题映射到实体种子，广度优先展开 1–3 跳；事实按与种子的距离及权重排序。
4. 节点上限包含文件节点，连线只引用已返回节点；数据库快照或视图裁剪会标记 `truncated`。
5. 问答只采用明确关系，返回结构化证据（docId、文件名、原句、两端节点）和兼容工作流的 `facts`。
6. RAG、GraphRAG、融合使用同一编号空间；界面明确显示请求模式、实际模式及降级原因。资料视为引用数据，不能覆盖系统指令。

## 接口

沿用 `/api/graph/status`、`subgraph?keyword=&depth=`、`entities?keyword=`、`rebuild`，新增 `/api/graph/sync` 查看当前用户的同步状态；问答沿用 `/api/rag/chat` 的 `mode=rag|graph|hybrid`。所有接口要求登录，不接收 ownerId。

Neo4j 事务协议及约束语法核对自官方文档：[事务](https://neo4j.com/docs/http-api/current/transactions/)、[唯一约束](https://neo4j.com/docs/cypher-manual/current/schema/constraints/create-constraints/)。本实现针对本机 5.26 的事务 HTTP API；后续升级 Neo4j 时应评估已被官方标为弃用的该接口，存储适配层可替换为 Query API 或 Bolt。
