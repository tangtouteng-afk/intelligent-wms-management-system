# 贡献规范

## 提交信息

采用 [Conventional Commits](https://www.conventionalcommits.org/zh-hans/)：

```
<type>(<scope>): <简要说明>

<可选：详细说明，列出改动要点>
```

- `type`：`feat` 新功能、`fix` 缺陷修复、`refactor` 重构、`perf` 性能、`test` 测试、`docs` 文档、`chore` 构建/杂项、`ci` 持续集成。
- `scope`（可选）：`backend`、`frontend`、`db`、`security`、`devops` 等。
- 说明要能看出改了什么，避免“修复”“更新”这类笼统描述。

示例：`fix(security): require inventory permission on stock batch API`

## 数据库变更

- 一律新增 Flyway 迁移（`V{n}__描述.sql`），**不要修改已发布的迁移脚本**，也不要在应用启动代码里执行 DDL。
- 含业务数据的库切勿重跑 V1（包含删表语句）。

## 提交前自检

```bash
# 后端
cd pressure-wms-backend && mvn -B test
# 前端
cd pressure-wms-frontend-v3 && npm run lint && npm test && npm run build
```

## 配置与密钥

密钥只通过环境变量或 `local-secrets.properties`（已在 `.gitignore` 中）注入，禁止写入仓库。
