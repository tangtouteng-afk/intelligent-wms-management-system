# 阶段2 加分项：工作流 / 编排（本地 DAG + Dify Workflow）

> 任务书原文（阶段2 任务-2）：
> 「探索一些工作流和编排相关的功能（在 dify 上，做的好可以适当加分）」

## 1. 做了什么

不是给问答页加一个按钮，而是把一次私有问答真正拆成**可观测、可替换、可编排**的节点：

| # | 节点 | 类型 | 说明 |
|---|---|---|---|
| 1 | 输入校验与会话准备 | start | 清洗问题、绑定 `owner_user_id`、生成/复用会话 |
| 2 | 意图识别与条件路由 | condition | 抽取仓储业务关键词；`auto` 模式下，关系/流程类问题走 `hybrid`，事实型问题走 `rag` |
| 3 | 私有向量检索 | retrieval | 进程内 bge-small-zh 向量化，只在当前用户分块里召回（并行分支 A） |
| 4 | 图谱事实检索 | graph | 关键词作种子在 Neo4j 做带 `owner` 隔离的子图扩展（并行分支 B） |
| 5 | 融合重排与去重 | rerank | 按相关度排序、截断 topK、图谱事实去重限长；图谱不可用时自动降级 |
| 6 | 上下文与提示词构建 | prompt | 拼接带 `[编号]` 的资料、图谱事实、隐私边界要求 |
| 7 | 大模型生成（可插拔） | llm | **本地 DeepSeek** 或 **Dify 工作流**；Dify 失败自动降级回本地链路 |
| 8 | 引用校验与后处理 | verify | 检查回答里的 `[n]` 是否落在本次提供的资料编号范围内 |
| 9 | 会话与引用落库 | persist | 写入 `rag_chat_message`，问答页历史可见 |

两条检索分支用固定守护线程池**并行执行**，每个节点记录 `status / durationMs / summary / details`，
前端把整条轨迹画出来，演示时能清楚看到「哪个节点走了、耗时多少、跳过了哪一支」。

## 2. 代码位置

后端（`pressure-wms-backend`）：

| 文件 | 作用 |
|---|---|
| `com.wms.workflow.WorkflowProperties` | `workflow.*` 配置（mode / dify base-url / api-key / timeout） |
| `com.wms.workflow.WorkflowTrace` | 节点执行轨迹（状态、耗时、摘要、明细） |
| `com.wms.workflow.DifyWorkflowClient` | Dify `/v1/workflows/run` 适配器 |
| `com.wms.service.WorkflowService` | DAG 编排、并行分支、智能路由、降级、落库 |
| `com.wms.controller.WorkflowController` | `/api/workflow/status`、`/api/workflow/run` |
| `com.wms.service.ChatService` | 把提示词/引用/图谱的静态工具方法改为包内可见，供编排复用（行为不变） |

前端（`pressure-wms-frontend`）：

| 文件 | 作用 |
|---|---|
| `src/views/rag/workflow.vue` | DAG 设计图 + 运行面板 + 节点轨迹（可展开每个节点的数据） |
| `src/views/rag/chat.vue` | 新增「工作流编排」模式，回答气泡显示引擎/路由/耗时，右侧显示最近一次轨迹 |
| `src/api/rag.js` | `workflowStatus()` / `workflowRun()` |
| `src/router/index.js` | 「智能知识库」分组新增第 4 项「工作流编排」 |

## 3. 接口

```http
GET  /api/workflow/status
  → { configuredMode, engine, engineLabel, dify{configured,baseUrl,endpoint,inputs},
      llm{mode,...}, graph{available,...}, supportedModes, nodes[], edges[] }

POST /api/workflow/run
  body: { "sessionId": "可选", "question": "电压表入库流程是什么？", "mode": "auto" }
  mode: auto | rag | graph | hybrid
  → 与 /api/rag/chat 兼容的 answer / sources / graph / degradeNote，
    外加 workflow{engine, engineLabel, route, totalMs, stepCount, steps[]}
```

所有接口走 Shiro `authc`，用户身份只从 session 取，请求体里的 `userId` 一律不信任。

## 4. 在 Dify 上接入（可选，不配也能完整演示）

### 4.1 准备 Dify 工作流

1. 打开 Dify（云端 `https://cloud.dify.ai` 或自建实例）→ 工作室 → 创建应用 → **工作流**。
2. 用右上角「导入 DSL 文件」导入 [`dify/wms-rag-workflow.yml`](dify/wms-rag-workflow.yml)。
3. 检查 LLM 节点的模型：在「设置 → 模型供应商」里配置好 **DeepSeek**，模型名 `deepseek-chat`；
   不同 Dify 版本的 DSL 字段略有差异，若导入提示模型未找到，按界面提示改一下 provider / name 即可。
4. 导入后的 4 个节点：`接收 WMS 上下文(start)` → `DeepSeek 生成回答(llm)` → `引用校验(code)` → `输出 answer(end)`。
   结束节点必须输出名为 **`answer`** 的变量，Java 适配器读的就是 `data.outputs.answer`。
5. 点「发布」，然后到「访问 API」页面生成 **API Key**（工作流的 API Key，形如 `app-...`）。

### 4.2 在 WMS 里配置

把 Key 写进 `pressure-wms-backend/src/main/resources/local-secrets.properties`
（该文件已被 `.gitignore` 忽略，不要提交）：

```properties
DIFY_API_KEY=app-你的工作流Key
DIFY_BASE_URL=https://api.dify.ai/v1     # 自建实例改成 http://你的地址/v1
WORKFLOW_MODE=auto                        # 可选：local 强制本地 / dify 走 Dify
```

也可以用同名环境变量，不用改文件。改完重启后端，`/api/workflow/status` 里
`engine` 会从 `local` 变成 `dify`。

### 4.3 调用链

```
WMS /api/workflow/run
  → 本地节点 1~6（检索/隔离/重排/拼提示词）
  → POST {DIFY_BASE_URL}/workflows/run
      Authorization: Bearer {DIFY_API_KEY}
      { inputs: { query, context, system, mode, owner }, response_mode: "blocking", user: "wms" }
  ← data.outputs.answer
  → 本地节点 8~9（引用校验 / 会话落库）→ 返回前端
```

**隐私边界**：Dify 只收到「当前用户」拼接好的上下文，不接触数据库、不接触其它用户的文档/向量/图谱。
`owner` 变量仅用于 Dify 侧日志区分终端用户。Dify 调用失败或超时会自动降级到本地 DeepSeek，
执行轨迹里该节点标记为 `degraded` 并给出原因，演示不会中断；想强制只走本地就设 `WORKFLOW_MODE=local`。

## 5. 自测（本机 2026-11-07）

```bash
# 登录拿 token/cookie
curl -s --noproxy '*' -c /tmp/c.txt -X POST http://localhost:8080/api/user/login \
  -H "Content-Type: application/json" -d '{"username":"demo_a","password":"123456"}'

# 编排状态（节点定义 + 引擎）
curl -s --noproxy '*' -b /tmp/c.txt http://localhost:8080/api/workflow/status

# 跑一次智能路由
curl -s --noproxy '*' -b /tmp/c.txt -X POST http://localhost:8080/api/workflow/run \
  -H "Content-Type: application/json" \
  -d '{"question":"电压表入库的流程是什么？","mode":"auto"}'
```

验收点：

- `workflow.steps` 有 9 个节点，`vector`/`graph` 状态随路由变化（跳过的分支是 `skipped`）
- `auto` 模式下含「流程/关系」的问题路由到 `hybrid`，普通事实问题路由到 `rag`
- 回答带 `[1]` 引用且 `verify.invalid` 为空
- 图谱停掉时自动降级为 `rag` 并在 `degradeNote` 里写明
- 配了 Dify Key 后 `engine=dify`，停掉 Dify 再问一次，`llm` 节点出现 `degraded` 且仍能正常回答
- 换 `demo_b` 登录检索不到 `demo_a` 的资料（隔离未被编排破坏）

### 5.1 本机实测结果（2026-11-07，全部通过）

| 用例 | 结果 |
|---|---|
| 后端离线编译 `mvn -o clean compile` | BUILD SUCCESS（新增 workflow 包 + 2 个类，无新增依赖） |
| 匿名访问 `/api/workflow/status`、`/api/workflow/run` | 401 |
| `/api/workflow/status` | `engine=local`，`llm.mode=deepseek`，`graph.available=true`，9 节点 / 9 边 |
| `auto` +「抽检比例是多少？」 | 路由 `rag`，`graph` 节点 `skipped`，回答「抽检比例为 5% [1]」，1.21s |
| `auto` +「入库流程涉及哪些岗位，它们之间是什么关系？」 | 路由 `hybrid`，向量+图谱两路均 `success`，列出供应商/库管员/质检员关系，1.82s |
| `rag` +「安全库存怎么设定？」 | 路由 `rag`，如实说明资料未覆盖设定规则，未编造，1.09s |
| `graph` +「入库」 | 路由 `graph`，`vector` 节点 `skipped`，`retrieved=0`，回答全部来自图谱事实，1.41s |
| `hybrid` +「质检员和入库单的关联」 | 两路都执行，回答判定「无直接关联」并分别举证，2.03s |
| 5 次运行的执行轨迹 | 每次 9 个节点、`stepCount=9`，`durationMs / summary / details` 齐全，`verify.invalid` 为空 |
| Dify 分支（临时注入不可达的假 Key + 假地址） | `status.engine=dify` → `llm.status=degraded`、`error=Connection refused` → 自动回落本地 DeepSeek，仍返回正确答案，`degradeNote` 说明原因 |
| 恢复正常配置后 | `engine=local`、`dify.configured=false`、`llm=deepseek`，服务 8080/9530/7474 全部在线 |
| `demo_b` 隔离 | `retrieved=0`、`sources=0`，回答明确提示无相关资料，未泄漏 `demo_a` 的文档 |
| 空问题 | `{"code":400,"message":"问题不能为空"}` |
| 前端 | 4 个改动文件 ESLint 0 error；dev server 已热编译 `workflow.vue`（`Compiled with 16 warnings` 均为既有 `dashboard/index.vue` 缩进问题） |
| Dify DSL | `js-yaml` 解析通过：4 节点（start/llm/code/end）、3 条边、无悬空边 |

> 说明：「图谱停掉自动降级」沿用任务三已验证的 `GraphContext.available=false → actualMode=rag` 逻辑，
> 本次未重复停 Neo4j；Dify 降级已用不可达地址实测覆盖同一降级链路。

## 6. 设计取舍与限制

- **为什么检索留在 Java 而不是全交给 Dify 的知识库**：任务二要求「相互隔离的本地隐私信息库」和实时嵌入更新，
  这些已经由 `rag_document / rag_chunk` + Neo4j 按 `owner_user_id` 实现。交给 Dify 会多一份数据副本、
  破坏隔离边界。因此 Dify 只负责生成端的编排，隐私相关节点仍在本系统内。
- **DSL 是参考模板**：Dify 版本迭代较快，导入后可能需要按界面提示调整模型供应商或字段；
  文档 4.1 也给出了手工建节点的节点清单与变量名。
- **并行分支**：本地引擎用 4 线程守护池跑两条检索分支；Dify 版本里这两支由 WMS 并发完成后再合并提交，
  不在 Dify 画布上重复。
- **未新增 Maven 依赖**：Dify 调用、JSON 处理、并发都用 JDK / 已有 Jackson 完成。
