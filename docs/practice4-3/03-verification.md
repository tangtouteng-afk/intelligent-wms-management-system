# 验证记录

验证日期：2026-11-17（Asia/Shanghai）。所有结果来自本分支的实际执行。

## 后端

交付脚本 `scripts/test-practice4-3.ps1 -Integration`：**64 tests / 0 failures / 0 errors / 0 skipped，BUILD SUCCESS**。

| 测试组 | 数量 | 验证内容 |
| --- | ---: | --- |
| KnowledgeExtractorTest | 7 | 最长非重叠实体、主动/被动方向、并列主语、否定、共现、编码与上限 |
| GraphTraversalTest | 5 | 多跳召回、跳数限制、文件名搜索、全部节点/边上限、无悬空边、共现不作为事实 |
| Neo4jHttpGraphStoreTest | 4 | 单事务替换、参数化、HTTP 200 内的 Cypher 错误、异常信息隔离 |
| GraphServiceTest | 5 | 待同步版本过滤、删除/外属主文档隔离、结构化证据、服务故障与禁用 |
| GraphSyncServiceTest | 6 | 提交后才同步、回滚不触发、失败重试、持久化删除、版本幂等、读取当前内容 |
| GraphChatTest | 3 | 纯图谱不做向量推理、无证据不调用生成、实际降级、融合统一编号与数据指令隔离 |
| GraphSyncDatabaseTest | 1 | 真实 MySQL：事务回滚、版本递增、退避、跨 Mapper 实例保留任务、属主隔离 |
| Neo4jLiveTest | 1 | 真实 Neo4j：幂等重放、更新替换、来源重命名、共享实体保留、删除清理与用户隔离 |
| GraphApplicationTest | 4 | Spring Boot 随机 HTTP 端口：上传→同步→问答→重命名→替换→删除、实际回滚、故障恢复、匿名访问被拒绝 |
| 原有 PickControllerTest / Stage2RegressionTest | 28 | 原有业务与阶段2回归；图谱相关断言按新的持久化任务语义更新 |

真实 MySQL 集成测试使用独立的 `wms_practice43_test`，只从业务库复制任务 2 表结构，不复制业务数据；随机 owner 的测试行完成后清理。Neo4j 只写新的 `WmsGraph*` 模型和随机测试 owner，结束后清理。原项目的 HTTP 服务未重启。

后端可执行 JAR 已打包成功，核对包含图谱类及 `graph-sync.sql`，不包含本机 `local-secrets.properties`。本机缺少的六个旧版打包依赖从 Maven 官方仓库获取并校验 SHA-1，未升级项目依赖版本。

启动修复后再次执行完整集成测试：64 项全部通过；使用开发任务对应的 Maven 命令在业务配置下实际启动，日志确认 Tomcat 监听 8081，匿名请求 `/api/graph/status` 返回业务码 401，定时同步查询正常。

Spring Boot 测试使用 hash 向量和 mock 生成模型，未调用付费大模型。不能将这些测试解释为对 DeepSeek 回答质量的评测。现有 XML 外部实体回归测试会输出预期的解析拒绝信息，测试结果通过。

## 前端

- 三个重写组件的定向 ESLint：0 errors。
- 完整生产构建：**Build complete，退出码 0**。沿用的其他业务页面仍有既有格式和 Sass 弃用警告；未声称全仓库 ESLint 无警告。
- 开发代理配置检查：`WMS_API_TARGET=http://127.0.0.1:8081` 正确生效。
- 使用构建产物和本机 Edge 执行 `browser-smoke.cjs`：**PASS**，无页面 JavaScript 异常。
- 覆盖图谱渲染、关系原文安全展示、无命中搜索、重建反馈、GraphRAG 模式、降级为 RAG、新会话清空及 1440px/390px 布局。
- 浏览器接口数据为脚本内明确的测试样例；真实数据库链路由上述 Spring Boot 集成测试覆盖。

截图：[图谱桌面](screenshots/graph-desktop.png)、[图谱手机](screenshots/graph-mobile.png)、[问答桌面](screenshots/chat-desktop.png)、[问答手机](screenshots/chat-mobile.png)。

## 实施中解决的问题

| 问题 | 处理 |
| --- | --- |
| 原目录有未提交修改 | 新建分支及 Git worktree，保留原目录修改 |
| 现有 Maven 默认源码级别与 JDK 17 不一致 | 明确配置 `maven.compiler.release=17` |
| 新工作区无法解析实际安装在项目根目录的 ECharts | 复用原项目根目录依赖；运行文档明确新克隆时需分别安装根目录与前端依赖 |
| 上传提交后图谱服务失败会丢失同步意图 | 文件事务内记录版本任务，提交后立即尝试，失败持久化并退避重试 |
| 未完成的新版本可能引用旧图谱 | 检索同时校验当前私有文档集合和待同步版本 |
| 旧抽取把嵌套词与共现当明确关系 | 最长非重叠实体、句内谓词、否定/被动语态、共现仅供浏览 |
| 新旧项目使用相同端口容易混淆 | VS Code 任务改用后端 8081、前端 9531，代理可配置 |
| 原资源规则会复制本机密钥配置到构建目录 | 改为运行时读取外部文件，并在 Maven 资源规则中排除本机配置 |
| VS Code 启动报 `NoClassDefFoundError: record`，旧 F5 配置仍使用 8080 | 本机 Maven profile 强制 Java 8，IDE 导入配置又被禁用，生成了错误的编译产物；编译插件显式设置 Java 17，启用自动导入，内部区间类型改用普通静态类，F5 启动前执行 Maven 编译并统一使用 8081 |

## 核心实现位置

需求和数据模型见前两份设计文档。代码阅读顺序：`RagService` → `GraphSyncService` / `GraphSyncJobMapper` → `KnowledgeExtractor` / `Neo4jHttpGraphStore` → `GraphService` / `GraphTraversal` → `ChatService` → `KnowledgeGraph` 与两份页面。
