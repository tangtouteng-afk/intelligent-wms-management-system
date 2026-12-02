# 阶段2 任务2：私有知识库 + RAG 智能对话

> 定位：**业务代码全部在 Java 工程里**，前端只访问 8080。
> 大模型通过 **DeepSeek Chat API 接入**（不本地部署 LLM）；
> 文本向量化用 **ONNX Runtime Java 进程内**的 bge-small-zh-v1.5 小模型；
> 向量库存 MySQL，Java 内做余弦检索。三层都做成接口，替换实现不动业务代码。

## 一、任务要求对照

| 任务书要求 | 本模块实现 |
|---|---|
| 选择、下载并本地部署一个小模型 **或** 使用 API 接入一个大模型 | **API 接入**：`DeepSeekChatModel` 调 `https://api.deepseek.com/chat/completions`，Key 从环境变量注入 |
| 针对不同用户或原系统资料构建相互隔离的本地隐私信息库 | `rag_document` / `rag_chunk` / `rag_chat_message` 三表均带 `owner_user_id`，所有 SQL 强制带此条件；原始文件字节存 MySQL，不落盘 |
| 用户 / 管理员可上传、下载、更新、删除（多类型） | `/api/rag/upload`、`/download`、`/update`、`/delete`；支持 txt/md/csv/json/log/xml/html/pdf/docx/xlsx |
| 文件到向量数据库的转换，实时嵌入与更新 | 上传即「抽取 → 分块 → 向量化 → 入库」；替换文件立即重建该文档全部向量；另有 `/reindex` 手动重建 |
| 结合 RAG 搭建私有化智能对话、问答界面 | `ChatService` 检索 → 带编号提示词 → DeepSeek → 返回引用；前端 `views/rag/chat.vue` 会话界面 |
| 探索工作流与编排（dify 加分） | 尚未实现，见第九节 |

## 二、总体架构

```
Vue 9530  ──/api──▶  Spring Boot 8080（Shiro session）
                        │
      ┌─────────────────┼──────────────────┐
      ▼                 ▼                  ▼
 RagController      ChatService      RagService
      │                 │                  │
      │                 ├─ EmbeddingEngine ─┤   ← local ONNX / http / hash 可插拔
      │                 ├─ VectorStore ─────┤   ← MySQL 内嵌向量库（可换 Chroma/Milvus）
      │                 └─ ChatModel ───────┼──▶ DeepSeek Chat API（云端，非本地部署）
      │                                    │
      └──▶ MySQL: rag_document / rag_chunk / rag_chat_message
```

**关键边界**：算法层只做「图片/文本 → 向量」和「提示词 → 回答」，
用户体系、权限、文件存储、向量持久化、会话记录**全部留在原 Java 工程**，
没有往 WMS 里塞任何 Python 业务代码。

## 三、数据模型（`docs/stage2/rag.sql`，其它组员克隆后必须执行）

| 表 | 作用 | 隔离字段 |
|---|---|---|
| `rag_document` | 文件名、类型、大小、原始字节 `LONGBLOB`、抽取文本、分块数、状态 | `owner_user_id` |
| `rag_chunk` | 分块文本 + `LONGTEXT` 归一化向量（内嵌向量库） | `owner_user_id` + `doc_id` |
| `rag_chat_message` | 会话消息与引用来源 JSON | `owner_user_id` + `session_id` |

文档状态：`READY`（已向量化）/ `NO_TEXT`（无文本）/ `UNSUPPORTED`（类型暂不支持解析，仍可下载）/ `ERROR`。

## 四、核心文件

| 位置 | 说明 |
|---|---|
| `rag/RagProperties.java`、`resources/application.yml` | `rag.*` 配置（Key 只用 `${DEEPSEEK_API_KEY:}` 占位） |
| `rag/EmbeddingEngine.java` + `LocalOnnxEmbeddingEngine` / `HttpEmbeddingEngine` / `HashingEmbeddingEngine` | 可插拔向量化；local 为默认 |
| `rag/WordPieceTokenizer.java` | 纯 JDK 实现的 BERT/BGE 中文 WordPiece，不依赖 Python tokenizers |
| `rag/ChatModel.java` + `DeepSeekChatModel` / `MockChatModel` | 可插拔生成端；DeepSeek 为默认，无 Key 时离线兜底 |
| `rag/VectorStore.java` + `JdbcVectorStore.java` | 内嵌向量库；owner 范围内余弦检索 + 词面重合加权 |
| `rag/TextExtractor.java` | 多类型文本抽取（PDFBox 解析 PDF，JDK zip 解析 docx/xlsx） |
| `service/RagService.java` | 上传/下载/更新/删除/重建索引/状态 |
| `service/ChatService.java` | 检索 → 提示词编排 → 会话落库 |
| `controller/RagController.java` | 10 个 REST 接口 |
| `entity/`、`mapper/` | `RagDocument` / `RagChunk` / `RagMessage` + 注解式 Mapper |
| `src/api/rag.js`、`src/views/rag/knowledge.vue`、`src/views/rag/chat.vue` | 前端知识库管理与问答界面 |
| `src/router/index.js`、`Navbar.vue` | 隐藏路由 `/rag/knowledge`、`/rag/chat` 与头像菜单入口 |

## 五、接口契约

统一 `baseURL=/api`，响应 `Result{code,message,data}`；全部接口需登录（Shiro `/**=authc`），
身份取自 session，不信任请求体里的 userId。

| 接口 | 方法 | 请求 | 返回 |
|---|---|---|---|
| `/rag/status` | GET | — | 引擎模式、文档/分块数、切分与检索参数、支持类型 |
| `/rag/documents` | GET | — | 当前用户文档列表（仅元数据，不含字节/全文/向量） |
| `/rag/upload` | POST | `{filename, content(base64), note}` | 文档元数据 + `chunkCount` |
| `/rag/download` | POST | `{id}` | `{filename, fileType, fileSize, content(base64), textContent}` |
| `/rag/update` | POST | `{id, filename?, content?, note?}` | 传 `content` 时重新抽取并**实时重建向量** |
| `/rag/delete` | POST | `{id}` | 删除行数（级联清向量） |
| `/rag/reindex` | POST | `{id}` | 用当前向量引擎重建索引 |
| `/rag/chat` | POST | `{sessionId, question}` | `{sessionId, answer, sources[], retrieved, chatMode, embeddingMode}` |
| `/rag/history` | GET | `?sessionId=` | 会话消息（含引用来源） |
| `/rag/sessions` | GET | `?q=&limit=50` | 历史会话列表：标题（首个提问）、轮次、最后更新时间；`q` 按问题/回答内容过滤并回带命中片段 |
| `/rag/history/clear` | POST | `{sessionId}` | 清空行数 |

`sources[]` 元素：`{ index, docId, filename, chunkIndex, snippet, score }`，前端以 `[编号]` 标签展示。
业务错误返回 `code=400/401/404`（HTTP 仍 200），前端 `request.js` 会 reject 并取 `message`。

## 六、配置（`application.yml`）

```yaml
rag:
  embedding:
    mode: ${RAG_EMBEDDING_MODE:local}       # local | http | hash
    model-path: models/rag/bge-small-zh-v1.5.onnx
    vocab-path: models/rag/vocab.txt
    max-seq-length: 128
    allow-hash-fallback: true
  chat:
    mode: ${RAG_CHAT_MODE:deepseek}
    api-key: ${DEEPSEEK_API_KEY:}           # 只从环境变量 / 本机密钥文件注入
    base-url: https://api.deepseek.com
    model: deepseek-chat
    temperature: 0.3
    timeout-ms: 60000
  chunk-size: 400
  chunk-overlap: 60
  top-k: 5
  min-score: 0.08
  max-file-bytes: 10485760
  max-chunks-per-doc: 300
```

模型下载、Key 配置与降级行为见 `docs/stage2/MODELS.md`。

## 七、本机演示步骤

1. 执行 `docs/stage2/rag.sql`；按 `MODELS.md` 放置两个 ONNX 权重与词表；在 `local-secrets.properties` 配 `DEEPSEEK_API_KEY`。
2. 重启后端 8080、前端 9530，登录 `demo_a / 123456`。
3. 头像菜单 → **私有知识库** → 选一份《电压表入库操作手册.txt》（或 pdf/docx）→ **上传并向量化**，表格出现 `READY` 与分块数。
4. 头像菜单 → **智能问答** → 输入「电压表入库的流程是什么？」→ 回答带 `[1] [2]` 引用，右下展开显示文件名、段落与相关度。
5. 问答页左侧「历史问答」侧边栏：列出该用户的全部会话（标题取首个提问、按最后提问时间倒序、标记当前会话），可点右上图标收起/展开（偏好记在 localStorage），顶部搜索框按**问题或回答内容**过滤并回带命中片段；点任一条回看当时的问答与引用，并可继续追问或删除整个会话。
6. 回到知识库：分别试 **下载**（得到原文件）、**更新**（换文件 → 分块数变化，即实时重嵌入）、**重建**、**删除**。
7. 换 `demo_b / 123456` 登录，确认看不到 `demo_a` 的文档，提问也检索不到对方内容（隔离验证）；历史问答侧边栏同样只含自己的会话，搜索也不会跨用户。

## 八、隐私与隔离设计

- 所有 `SELECT / UPDATE / DELETE` 都带 `owner_user_id`；下载接口按属主取文件字节。
- 列表接口不返回 `content` / `text_content` / `embedding`；只有服务端内存里参与计算。
- 原始文件存数据库，不落盘、不写日志；日志只记录 userId、docId、分块数、引擎模式。
- 检索前先由 SQL 把范围限定在当前用户，提示词里再声明「不得泄露其他用户资料」，双重约束。
- DeepSeek 只收到「当前用户检索到的片段 + 问题」，不传用户表、不传全库文件。

## 九、自测结果

| # | 用例 | 结果 |
|---|---|---|
> 2026-11-07 在 `wms-vscode` 上用 `demo_a / demo_b` 实测，端到端脚本 **27 / 27 全部通过**，
> 另做多类型文件与前端代理专项测试，测试后已清空所有演示数据。

| # | 用例 | 结果 |
|---|---|---|
| 1 | `mvn -o compile`（onnxruntime 1.16.3 + pdfbox 2.0.30） | 通过，246 个源文件编译成功，Java 8 语法 |
| 2 | `rag.sql` 建表 | `rag_document` / `rag_chunk` / `rag_chat_message` 3 张表创建成功 |
| 3 | 状态接口 | `embedding.mode=local, ready=true`（bge-small-zh，512 维 / 21128 词表）；`chat.provider=DeepSeek API` |
| 4 | 上传 → 抽取 → 分块 → 向量入库 | txt / md / csv 均 `status=READY`，chunks>0 |
| 5 | 多类型文件 | docx / xlsx / pdf / html / json 全部抽取成功并进入检索；问答一次命中 5 种来源 |
| 6 | 下载 / 更新 / 重建 / 删除 | 下载字节一致；只改备注不重建；换内容立即重嵌入，问答从「抽检 5%」变为「全检 100%」；重建、删除均通过 |
| 7 | RAG 问答 + 引用 | 返回答案与带文件名/段落/相关度的引用；未配 `DEEPSEEK_API_KEY` 时自动走离线抽取式回答并明确提示 |
| 8 | 用户间隔离 | `demo_b` 列表为空，越权下载/删除 404，越权问答 0 条引用 |
| 9 | 会话历史 / 清空 / 未登录 | 历史落库 user+assistant，清空成功，匿名访问 401 |
| 10 | 前端 9530 代理 | 经 `localhost:9530/api` 登录并读取 RAG 状态成功（仅 Cookie，无跨域问题） |
| 11 | 前端 ESLint / 构建 | ESLint 0 error；`npm run build` 产物含「私有知识库 / 智能问答」新页面 chunk |
| 12 | 缺陷修复 | 修复 `rag_document.error_msg` 显式写 null 导致上传 500；修复提示词换行打断 `[编号]` 结构 |

> **唯一未实测项**：真实 DeepSeek 云端生成。本机没有 API Key，因此生成端走离线兜底；
> 按 `MODELS.md` 配好 `DEEPSEEK_API_KEY` 后无需改代码即自动切换为 `deepseek` 模式。

## 十、百万级向量检索扩展演进与编排集成

- **Dify 工作流编排（已完成）**：通过 `WorkflowService` + `DifyWorkflowClient` 支持本地并行 DAG 与 Dify Workflow 双模式自动切换及异常降级。
- **单机内嵌向量库的适用边界与百万级分块演进路线**：
  - **当前选型权衡**：`JdbcVectorStore` 基于 MySQL `rag_chunk` 按 `owner_user_id` 过滤后在 JVM 进程内计算余弦相似度 + 中文词面重合加权。在个人/部门级私有知识库（单用户百~千级分块）场景下耗时仅毫秒级，兼具零外部组件部署优势。
  - **百万级分块演进方案**（业务层仅依赖 `VectorStore` 接口，切换存储实现零侵入）：
    1. **专用向量引擎接入（Milvus / Qdrant / PostgreSQL pgvector）**：新增 `MilvusVectorStore` 实现 `VectorStore`，将 512 维归一化浮点向量存入独立 Collection，替代全量反序列化扫描。
    2. **多租户隔离（Partition Key）**：以 `owner_user_id` 作为 Milvus `Partition Key`（或 Qdrant Payload Index），检索时先下推标量过滤再走向量近似最近邻（Filtered ANN），兼顾租户物理/逻辑隔离与高基数扩展性。
    3. **HNSW 索引参数调优**：采用 `HNSW`（如 `M=16, efConstruction=200, ef=64~128`）或磁盘友好的 `DiskANN` 索引，将检索复杂度从 `O(N)` 降至对数级，支撑百万~千万级分块十毫秒级召回。
    4. **混合召回（Dense + Sparse BM25）与重排（Rerank）**：针对仓库物料编码、单据号、国标编号等精确词面查询，采用「BGE 稠密向量召回 Top-50 + Elasticsearch/Milvus BM25 稀疏召回 Top-50 → RRF（Reciprocal Rank Fusion）倒数秩融合 → `bge-reranker-base` Cross-Encoder 精排 Top-5」两阶段管线，兼顾语义泛化与专有名词精确命中。
- **任务3 GraphRAG（已完成）**：复用 `rag_document.text_content` 做实体关系抽取写入 Neo4j，问答页提供「RAG / GraphRAG / 融合」开关，图谱可视化见 `03-graphrag.md`。
