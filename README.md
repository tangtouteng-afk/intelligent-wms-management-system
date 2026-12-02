# Pressure WMS — 压力表仓储管理系统

![Java](https://img.shields.io/badge/JDK-17-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-2.7-brightgreen)
![Vue](https://img.shields.io/badge/Vue-3.5-42b883)
![Vite](https://img.shields.io/badge/Vite-5-646cff)
![Redis](https://img.shields.io/badge/Redis-7-dc382d)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ed)

基于 **Spring Boot + Vue 3 (Vite + Element Plus + Pinia) + ONNX Runtime + Neo4j + DeepSeek** 的压力表行业智能仓储管理系统（WMS），覆盖采购、入库、质检、库存、领料审批、成品出库、批次追溯全业务闭环，并集成**人脸活体登录**、**私有知识库 RAG 问答**、**Neo4j 知识图谱（GraphRAG）**与**工作流编排**能力。

---

## 系统架构

```mermaid
flowchart LR
    User["浏览器 / 前端 (Vue 3 + Vite + Element Plus + Pinia)"] --> Nginx["Nginx 反向代理 (:9530)"]
    Nginx -->|/api/*| API["Spring Boot 后端 (:8080)<br/>Shiro RBAC · Swagger UI"]
    API --> MySQL[("MySQL 8<br/>业务数据 + CAS 防超卖")]
    API --> Redis[("Redis 7<br/>热点缓存 · 活体 Challenge<br/>登录限流 · 分布式发号")]
    API --> ONNX["进程内 ONNX Runtime<br/>YuNet + SFace + MiniFASNetV2<br/>bge-small-zh-v1.5"]
    API --> Neo4j[("Neo4j (可选)<br/>知识图谱 GraphRAG")]
    API --> LLM["DeepSeek API / Dify<br/>智能问答与工作流编排"]
```

---

## 核心特性

- **WMS 全流程闭环**：基础主数据、采购订单、原料入库与质检、库存查询与盘点、领料申请与分管仓管员审批、生产领料、成品入库与销售出库、全链路批次追溯。
- **高并发与安全基线**：
  - 数据库级原子条件更新（CAS）防库存超卖；
  - Redis 分布式活体 Challenge 与热点主数据 Cache-Aside 缓存（含熔断降级）；
  - Apache Shiro RBAC 细粒度权限控制；
  - 密码采用 PBKDF2-HMAC-SHA256 随机盐哈希（兼容存量 MD5 登录透明升级）。
- **AI 能力（Java 进程内全内嵌，无需独立算法服务）**：
  - **人脸识别与活体检测**：YuNet 检测 + 五点对齐 + SFace 特征提取 + MiniFASNetV2 静默活体；
  - **私有知识库 RAG**：支持 PDF / DOCX / TXT / MD 解析、WordPiece 分词、ONNX `bge-small-zh-v1.5` 向量化、DeepSeek 对话生成；
  - **知识图谱 GraphRAG**：实体关系抽取同步至 Neo4j，支持 `rag` / `graph` / `hybrid` 三种检索模式；
  - **工作流编排**：支持本地 DAG 与 Dify Workflow 自动切换与降级。

---

## 目录结构

```text
pressure-wms/
├── pressure-wms-backend/     # Spring Boot 2.7 (JDK 17) 后端服务（含 ONNX/RAG/GraphRAG）
├── pressure-wms-frontend-v3/ # Vue 3 + Vite 5 + Element Plus + Pinia 现代前端
├── docs/                     # 架构设计、阶段演进与联调文档
├── models/                   # 本地 ONNX 模型权重（不入库，需按文档下载）
│   ├── face/                 # sface.onnx / yunet.onnx / 2.7_80x80_MiniFASNetV2.onnx
│   └── rag/                  # bge-small-zh-v1.5.onnx / vocab.txt
└── scripts/                  # 本地测试与辅助脚本
```

---

## 环境要求

| 组件 | 推荐版本 | 说明 |
| :--- | :--- | :--- |
| JDK | 17 | 后端编译与运行 |
| Maven | 3.8+ | 后端依赖管理与构建 |
| Node.js | 22 LTS，至少 22.13 | 前端构建、代码检查及测试，CI 与 Docker 使用 22.x |
| MySQL | 8.0+ | 主业务数据库（默认库名 `wms_ai`） |
| Redis | 6.0+ | 活体 Challenge 与主数据缓存（不可用时自动降级） |
| Neo4j | 5.x（可选） | 知识图谱与 GraphRAG（HTTP 7474 端口） |

---

## 快速启动

### 方式一：Docker Compose 一键启动（推荐）
```bash
cp .env.docker.example .env
# 按需修改 .env 中的数据库密码与 DEEPSEEK_API_KEY
docker compose up -d --build
```
启动后访问 `http://localhost:9530`。后端 API 监听 `8080`，首次启动由后端 Flyway 对空库建表和初始化角色权限。可在同一份 `.env` 中设置 `REDIS_PASSWORD`，服务和健康检查共用该值。

首次安装前，修改 `.env` 中所有示例密码，设置 `WMS_BOOTSTRAP_ENABLED=true`、`WMS_BOOTSTRAP_USERNAME` 和至少12位的 `WMS_BOOTSTRAP_PASSWORD`。空库启动时创建默认企业、系统管理部门及首个管理员；已有用户时不新增账号、不重置密码。登录成功后设置 `WMS_BOOTSTRAP_ENABLED=false` 并删除初始化密码配置。不要使用文档中的历史演示账号作为新安装凭据。

Compose 为新数据卷创建库级账号 `wms_app`，后端通过 `WMS_DB_USERNAME` 使用该账号。已有 MySQL 数据卷不会因新增 `MYSQL_USER` 自动创建账号，升级前须由数据库管理员创建或授权应用账号。MySQL、Redis 和后端发布端口默认仅绑定 `127.0.0.1`。

生产部署使用 `docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build`，须提供独立的 `WMS_DB_ROOT_PASSWORD`、应用数据库密码和非空 Redis 密码，并准备真实 ONNX 模型。生产配置关闭 Swagger、Mock 人脸回退和哈希向量回退。TLS 在入口代理配置，实际发布前仍须完成备份恢复及容量验收。

### 方式二：本地开发启动

### 1. 初始化数据库
新安装时在 MySQL 创建空的 `wms_ai`，随后启动后端。Flyway 按版本执行 `src/main/resources/db/migration` 中的脚本。

已有数据库升级前先备份，并在恢复副本演练。已有 `flyway_schema_history` 的库按版本继续迁移并校验已执行脚本。旧版手工安装或旧 Docker 数据卷如缺少迁移记录，先核对 V1 的表结构、V2 的采购累计入库/领料退料字段和序列号关联表、V3 的角色权限数据。只有确认完整达到 V3 后，才在首次升级时设置 `FLYWAY_BASELINE_ON_MIGRATE=true`，成功后恢复默认值。部分升级的库需先按实际版本补齐缺项。含业务数据的库切勿重跑 V1，其中包含删表语句。

本轮 V9–V13 升级需停止旧版本业务写入：V9 将同物料、库位的 NULL/空批次余额合并，累加库存与锁定数，保留最小库存ID及最近出入库时间，并禁止 NULL 批次；库存流水保留。V10 接管原启动时扩展字段迁移，失败将阻止启动，不再每次启动自动分配物料负责人。V11 增加仅管理员默认拥有的 `integration:sync:write` 权限。V12 保留领料申请数量（旧单据未知值为 NULL）。V13 建立领料来源唯一出库凭证，历史重复引用需另行对账。

销售和退货出库正常扣库。领料出库须关联已完成、同仓库的领料单，并与其物料、库位、批次、实发数量完全一致；同一来源只能确认一次。成品序列号须能核对实际入库库位，历史缺少来源凭证的成品应先对账补齐。质检记录保留，结论更正通过新增复检完成。

盘点入口为“库存领料 → 库存盘点”；领料页面支持选择仓库、配料锁库、实发复核、签收及退料。手工库存调整填写增减量，负数表示调减。盘点差异须由有复核权限的人员审核。

知识库默认最多精确检索10000个分块，按256条分页读取并保留 Top-K，超过容量明确拒绝，避免默默遗漏资料。可通过 `RAG_MAX_SEARCH_CHUNKS` 调整；该实现仍是有容量限制的精确检索。离线检索基准和10000分块检查见 `RagRetrievalCapacityTest`，真实模型的召回质量、引用准确率和生成幻觉率须另外验收。

### 2. 配置本机密钥（严禁提交至 Git）
复制模板文件并填写真实密码与 API Key：
```bash
cp pressure-wms-backend/src/main/resources/local-secrets.properties.example \
   pressure-wms-backend/src/main/resources/local-secrets.properties
```
主要配置项：`WMS_DB_PASSWORD`、`REDIS_PASSWORD`、`DEEPSEEK_API_KEY`、`NEO4J_PASSWORD`、`DIFY_API_KEY`。

### 3. 准备本地 ONNX 模型（可选）
按 [docs/stage2/MODELS.md](docs/stage2/MODELS.md) 下载模型文件并放入 `models/face/` 与 `models/rag/`。缺失模型时系统可按配置自动降级运行。

### 4. 启动后端
```bash
cd pressure-wms-backend
mvn spring-boot:run
```
默认监听端口：`8080`（可通过 `server.port` 覆盖）。
启动后可访问在线接口文档：`http://localhost:8080/swagger-ui.html`。

### 5. 启动前端（Vue 3 + Vite）
```bash
cd pressure-wms-frontend-v3
npm install
npm run dev
```
开发服务默认监听 `9532` 端口，代理目标默认 `http://127.0.0.1:8080`（可通过 `VITE_API_TARGET` 环境变量覆盖）。

---

## 文档导航

### 本地启动连接失败排查

Vite 报 `ECONNREFUSED 127.0.0.1:8080` 时，先检查后端启动日志；前端代理目标默认是该地址。若日志出现 `Detected resolved migration not applied to database: 10`，说明数据库已执行较高版本但漏执行V10，不能靠修改前端端口解决。

应先备份、核对迁移记录和校验结果，再对缺失V10执行一次定向迁移（`outOfOrder=true`、`target=10`），随后恢复默认启动配置继续执行后续迁移。不要关闭Flyway、删除迁移记录或对现用库重跑初始化脚本。`scripts/FlywayV10Recovery.java` 提供本机开发库专用工具：默认只读，显式 `--repair` 才会在成功备份后补V10，记录异常时拒绝修改，已升级完成时只做校验。此工具须在项目根目录通过包含后端编译类和Maven依赖的Java classpath运行。

该恢复路径由 `MigrationBootstrapDatabaseTest` 覆盖：复现V11已执行而V10缺失，验证只补V10，再用默认配置升级到V13并通过校验。

- [模型下载与本地推理说明](docs/stage2/MODELS.md)
- [人脸识别与活体登录设计](docs/stage2/01-face-login.md)
- [私有知识库与 RAG 智能问答](docs/stage2/02-rag-chat.md)
- [知识图谱与 GraphRAG](docs/stage2/03-graphrag.md)
- [RAG 百万级向量演进方案](docs/stage2/04-rag-vector-scale-design.md)
