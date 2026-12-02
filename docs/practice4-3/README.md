# 实训 4-3：GraphRAG 重写版

本分支为 `feature/practice4-3-rewrite`，独立工作区在 `D:\31294\codex\wms-practice4-3`。原项目 `D:\wms\wms-vscode` 的未提交修改仍保留在原处。

## 交付内容

[需求规格](01-requirements.md) → [架构设计](02-architecture.md) → 抽取/存储/遍历/持久化同步/问答与页面实现 → [验证记录](03-verification.md)。示例资料为 [demo-warehouse.txt](demo-warehouse.txt)，截图在 [screenshots](screenshots)。

## 本机运行

1. VS Code 打开本工作区。Java 使用 JDK 17；Maven 路径沿用 `.vscode/settings.json`。前端沿用项目原有 Webpack 4，需 `--openssl-legacy-provider`（现有 npm 脚本已配置）。
2. 本机已复用原项目的依赖与模型目录。换电脑或重新克隆时，在项目根目录和 `pressure-wms-frontend` 分别执行 `npm install`；模型按 `docs/stage2/MODELS.md` 准备，或配置现有模型 API。
3. 将数据库、Neo4j 和模型密钥放在 `pressure-wms-backend/src/main/resources/local-secrets.properties`（已被 Git 忽略且不会打入 JAR）；模板见现有 `.example` 文件。必要变量为 `WMS_DB_PASSWORD`、`NEO4J_PASSWORD`，自然语言生成可配置 `DEEPSEEK_API_KEY`。运行 JAR 时也可在工作目录放置外部 `local-secrets.properties`。
4. 启动本机 MySQL 与 Neo4j 5.26；已有项目的 `wms` 数据库及任务 2 表应先准备完成。启动账号需要建表权限，`kg_sync_job` 表由 Flyway 迁移 `V4__stage2_ai_tables.sql` 创建。
5. 在 VS Code 的“运行任务”中分别运行 `practice4-3: backend (8081)` 和 `practice4-3: frontend (9531)`，访问 `http://localhost:9531`。新端口避免与原项目 8080 冲突；前端代理由 `WMS_API_TARGET` 指向 8081。
   也可按 F5 选择 `PressureWmsApplication (8081)`；调试前会先执行 Maven 编译，并固定使用 JDK 17 和后端工作目录。任务启动与 F5 调试任选一种，避免重复占用 8081。
6. 登录后进入“智能知识库”。首次使用新模型时，在图谱页点击“重建图谱”，将已有私有文档转换到新的 `WmsGraph*` 模型。旧 `Kg*` 数据不参与新模块查询。

Neo4j 默认 HTTP 地址为 `http://127.0.0.1:7474`，数据库 `neo4j`。配置沿用 `graph.*`；`graph.sync-interval-ms` 默认 15000。同步失败不阻止已提交的文件保存，任务保留并以 5–300 秒退避重试；未同步版本暂不参与图谱问答。

## 演示步骤

1. 在知识库上传示例资料，图谱页查看实体/关系与待同步数。
2. 搜索“入库单”，切换 1/2/3 跳；点击连线查看方向、来源与完整证据句，也可点击下方关系列表。
3. 在问答页选择 GraphRAG，提问“谁审核入库单？”；展开证据，再查看本次关系图。
4. 切换 RAG 和融合模式，观察原文与图谱的引用编号。提问“库管员可以审批出库单吗？”，确认引用保留“不得审批”。
5. 用新文件替换原文，再重命名、重建、删除，确认旧关系消失且引用文件名同步。
6. 另一个用户登录后，不能看到上述文档、节点、关系或问答记录。
7. 在测试环境模拟图数据库故障，上传仍保存；图谱待同步数增加，恢复后自动重试。回滚文件事务不会留下图谱或同步任务。

## 测试

```powershell
# 普通测试，不连接真实数据库；需要已安装的 Maven 依赖
./scripts/test-practice4-3.ps1

# 完整集成测试，读取本机密钥，不输出凭据
./scripts/test-practice4-3.ps1 -Integration

cd pressure-wms-frontend
node node_modules/eslint/bin/eslint.js src/components/KnowledgeGraph/index.vue src/views/rag/graph.vue src/views/rag/chat.vue
npm run build
```

集成测试仅写 `wms_practice43_test` 数据库与随机的 Neo4j 测试用户，结束后清理测试行。Spring Boot 测试从现有 `wms.rag_*` 复制表结构，不复制业务数据。测试使用 hash 向量和离线回答，未调用付费模型。

浏览器验证使用 Node 20+、Playwright 与 Edge，运行 `node docs/practice4-3/browser-smoke.cjs`；可用 `WMS_PLAYWRIGHT_PATH` 指定已安装的 Playwright 模块。该脚本启动临时静态服务器并使用明确的接口样例数据，验证页面交互及截图；真实数据库链路由 Java 集成测试验证。

## 限制

- 规则抽取主要覆盖仓储领域。共现边不会作为问答事实；复杂指代、复合条件和通用领域文本可能缺少可用关系，应使用原文 RAG 或补充抽取规则。
- 大图采用有界快照和内存遍历，裁剪会明确提示；它不保证在已裁剪快照外的实体一定可检索，后续可替换为 Neo4j 原生路径查询。
- MySQL 与 Neo4j 采用持久化任务实现最终一致性。服务不可用时，待同步文档会临时退出图谱检索；原文 RAG 仍可用。
- 本次未对真实 DeepSeek 自然语言回答质量作评分；配置有效 Key 后需结合自己的业务资料验收。
