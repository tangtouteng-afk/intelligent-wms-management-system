# 电压表仓储系统 · 项目复习笔记

## 一分钟介绍

我做的是电压表仓储系统，主要负责登录和生产领料。仓库需要知道一批物料放在哪个货位、还有多少可领，也要能追到是哪张单据改变了库存。以领料为例，员工先提交申请，审批通过后生成领料单，拣料时预占库存，核验并签收后才扣实际数量。项目还提供知识库问答，能从上传的文档中找依据，回答时带回来源。

前端用 Vue，接口请求集中在 `pressure-wms-frontend/src/api`。后端用 Spring Boot，Controller 接收请求，Service 判断业务条件并组织事务，MyBatis Mapper 读写 MySQL。业务入口还包括采购、入库、质检、成品、出库、盘点、库存预警和批次追溯。读代码时，可以跟一张单据走，找到“谁能操作、操作前是什么状态、操作后哪条库存发生变化”。

## 登录后，系统怎么认出我？

1. 前端向 `POST /api/user/login` 提交用户名和密码。`UserController.login` 构建 `UsernamePasswordToken`，调用 Shiro 的 `subject.login(token)`。
2. `MyShiroRealm` 提供账号认证信息，`HybridCredentialsMatcher` 调用 `PasswordUtils.matches` 校验密码。项目支持 PBKDF2 加盐哈希，也兼容旧密码格式，匹配成功时可以升级旧哈希。
3. 登录接口取出 Shiro Session ID，以 `token` 字段返回。前端的 `src/utils/request.js` 在后续请求头里带上 `X-Token`。所以面试时如果被问“这个 token 里编码了哪些用户信息”，可以直接回答“这里的值是服务端会话编号”。
4. 登录确定操作者身份，审批时还要检查操作者能否审批这一张单。普通仓管的审批范围和物料负责人有关，而且不能审批自己提交的申请。前端隐藏按钮只能改善界面体验，后端还会检查审批资格。

## 生产领料什么时候改变库存？

| 操作 | 后端方法 | 发生的变化 |
| --- | --- | --- |
| 新建、提交申请 | `createApplication`、`submitApplication` | 先保存为 DRAFT，再提交为 SUBMITTED。此时仍可查询到原来的库存。 |
| 审批 | `approveApplicationAs`、`rejectApplicationAs` | 校验审批资格，更新时带上预期旧状态，避免同一申请被重复审批。 |
| 生成领料单 | `createPickDocument` | 根据已批准的申请建单。申请单记“谁申请、谁批”，领料单记“怎么拣、怎么领”。 |
| 执行拣料 | `executePick` | 领料单从 CREATED 进入 PICKING，按物料、货位、批次预占计划数量，写领料明细。 |
| 核验 | `checkPick` | 从 PICKING 进入 CHECKING，记录明细的实领数量、PASS 或 FAIL 及备注。 |
| 签收完成 | `completePick` | 从 CHECKING 进入 COMPLETED。通过的明细扣实领量并释放计划占用量；失败的明细释放占用。 |
| 退料 | `returnPick` | 按退料明细调用库存入库逻辑，更新领料记录。 |

**拿数字讲防超扣。** 某批次总量 100，已锁 20，可用量就是 80。A、B 同时各领 60，即使两人页面都显示 80，数据库也只允许其中一次预占成功。对应 `InventoryMapper.xml` 的关键 SQL 可简化为：

```sql
UPDATE inventory
SET locked_quantity = locked_quantity + 60
WHERE inventory_id = ?
  AND quantity - locked_quantity >= 60;
```

第一笔成功后总量仍为 100，已锁变成 80，只剩 20 可用。第二笔的条件不成立，影响行数为 0，业务层据此处理失败。若第一笔核验通过，实际发出 55，签收后总量变为 45，已锁回到 20，可用量为 25。

**同一张单点两次完成怎么办？** 两个请求都尝试把同一张单从 CHECKING 改为 COMPLETED。只有仍处于旧状态的那次更新能成功。这个“旧值符合预期才更新”就是这里的 CAS。库存条件保护不同单据争抢同一份库存，状态条件保护同一单据重复流转。Service 方法上的事务又保证某条明细处理抛出异常时，同一事务里已经做过的修改一起回滚。

## Redis 在哪里用到了？

### 物料、货位和库区资料缓存

库存列表可能有几十行，却反复出现同一种物料。`BasicDataCacheService` 先把待查 ID 去重，用一次 `multiGet` 批量读取缓存。命中的直接使用，缺哪些 ID 就批量查哪些，再把结果写回 Redis。物料的键形如 `wms:cache:material:42`，货位和库区分别用 `location` 和 `storage` 前缀。

| 面试追问 | 项目里的处理 |
| --- | --- |
| 查一个不存在的物料会怎样？ | 数据库也查不到时，缓存特殊值 `__NULL__`，保留 60 秒。反复查询同一个无效 ID 时，可以减少回源，这对应缓存穿透问题。 |
| 为什么过期时间带随机数？ | 正常记录保留 1800 秒，再随机加 0～300 秒。一批记录同时写入后会分散过期，减轻集中回源。 |
| 物料名称改了怎么办？ | 写入路径可以调用对应的 evict 方法删除旧键，下次查询回源。删除缓存和写 MySQL 是两个动作，不能据此承诺强一致。 |
| Redis 连不上会拖慢列表吗？ | Lettuce 配置的连接超时为 150 毫秒、命令超时为 250 毫秒。基础资料缓存捕获异常后进入 5 分钟冷却期，期间直接读数据库，避免每次请求都等待 Redis 超时。 |
| 库存扣减要先拿 Redis 分布式锁吗？ | 本项目的领料路径调用 MySQL 条件更新。列表里缓存的物料资料可以帮忙展示名称，库存能否预占由数据库里的当前数量决定。 |

### 人脸活体挑战的临时状态

`LivenessChallengeStore` 用 `wms:face:challenge:` 加会话标识作键，给挑战记录设置过期时间。客户端连续提交采集结果时，服务端用 Lua 在 Redis 内完成“核对当前票据、检查有效期、换发票据”，并保留原有剩余有效期。两次请求拿同一张旧票据并发提交时，先成功的一次会换掉票据。

Redis 不可用时，代码提供进程内 `ConcurrentHashMap` 作为后备，冷却时间为 30 秒。这里保存的是短期挑战进度。切到另一台实例时，本机内存中的挑战无法共享，已有 Redis 挑战也不能假设已经复制到本机。聊天历史则由 `ChatHistoryService` 调用 `RagMessageMapper` 写入数据库。

## 知识库怎样从文档得到答案？

1. **上传。** `RagService.upload` 接收文件名和整个文件的 Base64 内容，提取正文并保存文档。这里的上传接口接收完整内容，没有上传分片编号、已传列表或合并步骤，所以不能把它讲成已实现断点续传。
2. **分块。** `buildChunks` 将正文切成有重叠的片段。配置类默认每块 400 个字符、相邻重叠 60 个字符，避免一句规则刚好在边界被切开。实际部署可覆盖默认值。
3. **向量化。** 本地模式使用 ONNX Runtime 加载 BGE 中文模型，把片段编码成向量，再归一化保存。`JdbcVectorStore` 通过 Mapper 保存片段和向量。项目也提供其他引擎模式。
4. **检索。** 用户提问时把问题也编码为向量。程序按当前用户读取候选片段，在 Java 中逐条算分。分数为“余弦相似度 + 0.15 × 词面重合度”，过滤低分再排序，默认最多取 5 条。这种做法容易实现，但单个用户积累的片段越多，每次扫描和计算的成本就越高。
5. **生成与引用。** `ChatService.ask` 组织问题和命中片段，交给配置的聊天模型，项目提供 DeepSeek 实现。服务端从检索结果组装来源并保存问答记录。引用能帮助核对模型使用了哪段材料，仍需检查原文是否支持回答。
6. **图谱增强。** 系统支持 rag、graph 和 hybrid 三种问答模式。图谱路径用 `GraphService` 获取实体关系上下文，混合模式可同时使用片段和关系。图数据由独立同步任务维护，`GraphSyncService` 把任务随文档事务登记，提交后处理，并支持重试待处理任务。文档已经保存和图谱已经同步是两个时点。

## 源码和测试速查

后端 Java 主包是 `pressure-wms-backend/src/main/java/com/wms`。从业务问题出发，可以直接按下面的文件名定位。

| 想回答的问题 | 优先看的实现 | 对应测试或其他入口 |
| --- | --- | --- |
| 登录 token 哪里来，旧密码怎么升级？ | UserController、MyShiroRealm、HybridCredentialsMatcher、PasswordUtils | request.js、PasswordSecurityTest |
| 谁能审批，签收为何只扣一次？ | PickController、PickServiceImpl、InventoryServiceImpl、InventoryMapper.xml | PickMaterialApprovalTest、WmsTransactionLoopTest |
| Redis 宕机、空值和随机过期怎么处理？ | BasicDataCacheService、RedisFastFailConfig、LivenessChallengeStore | RedisIntegrationUnitTest，用模拟 Redis 验证相关分支 |
| 上传后怎样找片段、拼回答？ | RagController、RagService、JdbcVectorStore、ChatService | RagProperties 可查默认参数 |
| 图数据库临时不可用怎么办？ | GraphService、GraphSyncService、Neo4jHttpGraphStore | GraphChatTest、GraphSyncServiceTest |

本笔记依据当前工作区主流程源码整理。测试名称用于定位现有用例，本次未启动服务或执行测试。
