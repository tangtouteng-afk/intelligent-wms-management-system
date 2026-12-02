# 文档索引

| 主题 | 文档 | 说明 |
| :--- | :--- | :--- |
| 项目总览与快速启动 | [../README.md](../README.md) | 架构、环境要求、启动与升级方式 |
| 贡献规范 | [../CONTRIBUTING.md](../CONTRIBUTING.md) | 分支、提交信息与数据库变更约定 |
| 人脸登录 | [stage2/01-face-login.md](stage2/01-face-login.md) | YuNet + SFace + MiniFASNetV2 活体登录 |
| 知识库 RAG | [stage2/02-rag-chat.md](stage2/02-rag-chat.md) | 文档解析、向量化与问答 |
| 知识图谱 GraphRAG | [stage2/03-graphrag.md](stage2/03-graphrag.md) | Neo4j 同步与混合检索 |
| 工作流编排 | [stage2/04-workflow-dify.md](stage2/04-workflow-dify.md) | 本地 DAG 与 Dify 降级 |
| 阶段二验收 | [stage2/05-review-and-verification.md](stage2/05-review-and-verification.md) | 回归与验证记录 |
| 模型下载 | [stage2/MODELS.md](stage2/MODELS.md) | ONNX 模型放置位置 |
| 图谱前端实践 | [practice4-3/README.md](practice4-3/README.md) | 需求、架构、验证与截图 |
| 修复计划 | [repair-plan.md](repair-plan.md) | 历史问题与修复路线 |
| 学习笔记 / 面试问答 | [WMS-study-notes.md](WMS-study-notes.md)、[interview-project-qa.md](interview-project-qa.md) | 背景资料 |

## 数据库表结构

表结构**只由 Flyway 管理**，迁移脚本位于
`pressure-wms-backend/src/main/resources/db/migration/`（SQL）与
`pressure-wms-backend/src/main/java/db/migration/`（Java 迁移 V8–V10）。

> `stage2/face_feature.sql`、`stage2/rag.sql` 仅作历史参考，对应表已包含在
> `V4__stage2_ai_tables.sql` 中，应用启动时自动创建，**无需手工执行**。
