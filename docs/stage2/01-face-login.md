# 阶段 2 · 任务 1：人脸识别登录模块

> 分支：`feature/stage2-modules`　|　工程：`pressure-wms-backend`（Spring Boot 2.7.18 / Shiro 1.11）+ `pressure-wms-frontend`（Vue 2 / Element UI）
> 定位：**所有业务代码都在 Java 工程里**，前端只访问 8080。算法实现做成可插拔接口，后续选「全 Java 内嵌」或「外部算法服务」都不用改业务与登录链路。

## 一、对应任务书条目

| 任务书要求 | 本模块落地位置 |
|---|---|
| 注册与特征提取入库（向量库） | `POST /api/face/register` → `FaceEngine.extract()` → `face_feature.feature`（512 维向量，逗号分隔） |
| 整合登录 / 登出 | `POST /api/face/login` 签发与密码登录**同一个 Shiro session**；登出复用原 `/api/user/logout` |
| 人脸信息更新管理 | `GET /api/face/records`、`POST /api/face/update`（重新采集或只改备注）、`POST /api/face/delete` |
| 图像隐私管控与隔离 | 不落原图、不返回向量、SQL 强制 `user_id`、身份只从会话取 |
| 个性化功能 | 登录方式写入 `localStorage.loginMethod`，人脸管理页按用户 + 登录方式展示不同欢迎语 |

## 二、代码清单

| 文件 | 作用 |
|---|---|
| `config/FaceAuthenticationToken.java` | 人脸登录令牌。**继承 `UsernamePasswordToken`**（Shiro Realm 默认不支持自定义 Token 类型） |
| `config/HybridCredentialsMatcher.java` | 密码登录仍走 MD5 比对；人脸登录直接放行，`MyShiroRealm` 一行未改 |
| `config/ShiroConfig.java` | 放行 `/api/face/login`、`/api/face/status` 为匿名；替换默认 matcher |
| `face/FaceEngine.java` | 算法抽象：`extract(byte[]) → float[]`、`similarity()` |
| `face/MockFaceEngine.java` | 联调占位实现（图片字节 SHA-256 → 512 维） |
| `face/HttpFaceEngine.java` | 调用外部算法服务（JDK 8 `HttpURLConnection`，无额外依赖） |
| `face/YuNetFaceDetector.java` | YuNet 人脸检测（12 个检测头解码）+ 五点关键点；未检测到人脸直接拒绝 |
| `face/LocalOnnxFaceEngine.java` | **local 默认实现**：ONNX Runtime Java 进程内跑「检测 → 五点对齐 → SFace 特征 → L2 归一化」 |
| `ai/ModelPathResolver.java` | 兼容「工作区根目录 / 后端模块目录」两种启动位置的模型路径解析 |
| `face/FaceProperties.java` / `FaceEngineConfiguration.java` | 配置绑定与按 `mode` 装配 |
| `entity/FaceFeature.java` / `mapper/FaceFeatureMapper.java` | 实体与注解式 Mapper，按用户操作全带 `user_id` |
| `service/FaceService.java` | 注册 / 1:N 比对 / 1:1 验证 / 列表 / 更新 / 删除 |
| `controller/FaceController.java` | 7 个 REST 接口 |
| `resources/application.yml` | `face.engine.*` 配置 |
| `docs/stage2/face_feature.sql` | 建表脚本（**其它组员克隆后必须执行**） |
| `src/api/face.js`、`src/components/FaceCapture/`、`src/views/face/`、`src/views/login/index.vue`、`src/router/index.js`、`Navbar.vue` | 前端：API、摄像头/上传采集组件、人脸管理页、登录页刷脸入口、路由与菜单入口 |

## 三、算法可插拔设计

```
FaceController → FaceService → FaceEngine（接口）
                                 ├─ local  ← 当前默认：ONNX Runtime Java 全内嵌（SFace 128 维）
                                 ├─ http   外部算法服务（Python / 云 API）
                                 └─ mock   联调占位；local 模型缺失时自动降级到这里
```

`application.yml`：

```yaml
face:
  engine:
    mode: ${FACE_ENGINE_MODE:local}         # local | http | mock
    url: ${FACE_ENGINE_URL:http://127.0.0.1:8000}
    token: ${FACE_SERVICE_TOKEN:}          # 服务间令牌，从环境变量注入，禁止写死
    similarity-threshold: ${FACE_SIMILARITY_THRESHOLD:0.45}
    max-samples-per-user: 5
    max-image-bytes: 8388608
    model-path: ${FACE_MODEL_PATH:models/face/sface.onnx}
    detector-model-path: ${FACE_DETECTOR_MODEL:models/face/yunet.onnx}
    detection-threshold: ${FACE_DETECTION_THRESHOLD:0.6}
    require-detection: ${FACE_REQUIRE_DETECTION:true}
    input-size: 112
    channel-order: RGB
    crop-mode: center
    allow-mock-fallback: true
```

切换方式：只改环境变量 `FACE_ENGINE_MODE`，**业务代码、登录链路、前端页面零改动**。
`local` 模式在 Spring Boot 进程内加载两个 ONNX 权重，无 Python / 无 8000 端口 / 无 OpenCV native；
权重文件不入库，下载与校验步骤见 `docs/stage2/MODELS.md`。任一权重缺失或加载失败时按
`allow-mock-fallback` 降级，`/api/face/status` 会返回 `ready=false` 与具体原因，不会静默假装识别成功。

> 预处理（与官方 FaceRecognizerSF 对齐流程一致）：
> **YuNet 检测人脸 → 取五点关键点 → 用双眼估计相似变换 → 对齐到 112×112 参考坐标
> → (p-127.5)/127.5 → NCHW → SFace → L2 归一化**。
> 关键点：早期版本只做居中裁剪，实测「仓库照片」与已注册人脸的余弦相似度高达 0.911，
> 即任意图片都能刷脸登录；加入检测后非人脸图被直接拒绝（401）。
> `require-detection=false` 可退回居中裁剪，但**仅限离线调试，切勿用于演示/生产**。

> ⚠️ 本项目 Maven 实际以 `-source 8` 编译（`spring-boot-dependencies` 的默认设置），
> 所以新增 Java 代码一律使用 Java 8 语法，不要写 `record` / switch 表达式 / 模式匹配 / `isBlank()`。

## 四、接口契约

统一走 `baseURL=/api`，登录后由 Shiro session cookie 识别身份（`X-Token` 亦可），响应为 `Result{code,message,data}`。

| 接口 | 方法 | 鉴权 | 请求体 | 返回 `data` |
|---|---|---|---|---|
| `/face/status` | GET | 匿名 | — | `mode`, `threshold`, `maxSamplesPerUser`, `mockNotice`, `myRecordCount` |
| `/face/login` | POST | 匿名 | `{image}` | `token`, `userId`, `username`, `realName`, `score` |
| `/face/register` | POST | 登录 | `{image, note}` | `id`, `total` |
| `/face/verify` | POST | 登录 | `{image}` | `matched`, `score`, `threshold` |
| `/face/records` | GET | 登录 | — | `[{id, userId, note, createdTime, updatedTime}]` |
| `/face/update` | POST | 登录 | `{id, image?, note?}` | `true / false` |
| `/face/delete` | POST | 登录 | `{id?}` | 删除条数 |

- `image`：纯 base64 或 `data:image/...;base64,` dataURL，上限 8 MB。
- `update` 中 `image` 省略表示**只改备注**，不重新采集。
- `delete` 省略 `id` 表示清空当前用户全部人脸。
- 业务失败返回 `code=400/401/404`（HTTP 仍 200），前端 `request.js` 会 reject 并取 `message`。

## 五、数据表与隐私

`docs/stage2/face_feature.sql`：`id / user_id / feature(MEDIUMTEXT) / note / created_time / updated_time`，外键 `user_id → user(user_id) ON DELETE CASCADE`。

| 隐私要求 | 实现 |
|---|---|
| 不存人脸原图 | 图片只在内存中 Base64 解码，提取完向量即丢弃；表内无图片字段/路径 |
| 不泄露向量 | `/face/records` 只返回元数据；`/face/login` 只返回 userId 与分数 |
| 按用户隔离 | 注册/查询/更新/删除的身份一律 `ShiroUtils.getCurrentUserId()`，不信任请求体里的 userId；所有按用户 SQL 带 `user_id` |
| 最小跨用户读取 | 只有 1:N 登录用 `selectAll()`，且其结果不对外暴露 |

已验证越权：用 admin 的会话去 `update` demo_a 的记录返回 404，对方数据不变。

## 六、接真实算法时的契约（http 模式）

Java 侧发：

```
POST {FACE_ENGINE_URL}/api/face/extract
Content-Type: application/json
X-Service-Token: {FACE_SERVICE_TOKEN}

{"image": "<base64，不含 data: 前缀>"}
```

算法侧返回：

```json
{"code": 200, "data": {"embedding": [0.012, -0.034, ...]}}
```

要求：返回 **L2 归一化**向量；检测不到人脸时返回 `code != 200` 并在 `msg` 写明原因。
算法侧只做纯计算，**用户体系、向量持久化、登录态全部留在 Java 工程**。

> 参考实现方向：`insightface` + `buffalo_l`（ArcFace 512 维）。注意 DeepSeek **不提供 embedding 接口**，
> RAG 的文本向量化由任务 2 的 `bge-small-zh-v1.5` 本地 ONNX 小模型完成，与人脸向量互不影响。

## 七、本机演示步骤（local 模式）

1. 确认后端 8080、前端 9530 已启动；`http://localhost:9530`。
2. 用 `demo_a / 123456`（或 `admin / 123456`）账号密码登录。
3. 先确认 `http://localhost:8080/api/face/status` 返回 `mode=local`、`ready=true`、`detectorReady=true`；任一为 false 时按 `MODELS.md` 补齐权重。
4. 右上角头像 → **人脸管理** → 用摄像头抓拍或上传一张正面近照 → 填备注 → **注册人脸**。
5. 退出登录 → 登录页点 **刷脸登录** → **再拍一张**（不必是同一个文件）→ **确认刷脸登录**。
6. 成功后头像菜单里「本次为刷脸登录」标签生效；人脸管理页可做 1:1 验证、更新备注、重新采集、删除、清空。

> **降级时（mode=local-fallback / mock）的重要限制**：占位算法对「图片字节」取哈希，不是人脸识别，
> 摄像头每次抓拍字节都不同，因此**必须用同一个图片文件**注册和刷脸。
> `ready=true` 时才是真实特征提取，摄像头连续抓拍可直接识别。

## 八、自测结果（2026-11-07，全部通过）

| # | 用例 | 结果 |
|---|---|---|
| 1 | `mvn compile` | 通过（Java 8 语法） |
| 2 | `/face/status` 匿名 | 200，`mode=local`、`ready=true`、`detectorReady=true`（SFace + YuNet 均已加载） |
| 3 | admin / demo_a 各注册一张脸 | 200，各自 `total=1` |
| 4 | 按用户隔离 | 各自只能看到自己的 1 条记录，且无 `feature` 字段 |
| 5 | 刷脸登录 1:N | A 图→admin、B 图→demo_a，分数 1.0 |
| 6 | 会话复用 | 刷脸 token 可访问 `/user/info`、`/material/page`（权限生效）、`/dashboard/stats` |
| 7 | 重复注册 | 400「该人脸已注册」 |
| 8 | 未注册的脸 | 401「人脸未识别」 |
| 9 | 1:1 验证 | 本人 1.0 通过 / 他人 0.0 不通过 |
| 10 | 越权更新 | 404，对方数据不变 |
| 11 | 更新 / 删除 / 未登录访问 | 更新后旧图失效新图可用；删除只影响本人；未登录 401 |
| 12 | 浏览器拓扑（全程经 9530 代理、仅 Cookie） | 刷脸登录 → getInfo → 业务接口全 200 |
| 13 | 前端编译 | 登录页 / 人脸管理页 chunk 均含新代码，ESLint 新文件无错误 |
| 14 | local 真实特征（非字节哈希） | 同一人脸重新压缩 + 亮度/尺寸变化后字节完全不同，相似度仍为 **0.966**，刷脸登录 200 |
| 15 | 非人脸拒绝 | 仓库照片未通过 YuNet 检测，注册/验证返回 400、刷脸登录返回 **401「未检测到清晰人脸」** |
| 16 | 检测解码校准 | YuNet 置信度 `sqrt(cls×obj)`：人脸图 0.910、非人脸图 0.002，阈值 0.6 稳定区分 |

## 九、后续与其它模块的共享约定

- **用户隔离字段统一用 `user_id`**（`wms.user.user_id`），任务 2 的隐私库、任务 3 的图谱都沿用；不要各造一套租户 ID。
- 新增 AI 服务端口建议 `8000`；服务间令牌走环境变量，不写进配置文件与 git。
- 数据库变更脚本统一放 `docs/stage2/`，其它组员克隆后先执行，否则后端起不来。
- 大作业「组员分工与贡献」建议按模块分节，附 Git 提交记录与演示段落；本模块的代码位置、接口契约、自测结果可直接引用。
- **已完成**：真实人脸算法 `local`（ONNX Runtime Java 全内嵌，YuNet 检测 + 五点对齐 + SFace 特征，见 `MODELS.md`）、任务 2 RAG（`02-rag-chat.md`）、任务 3 GraphRAG 与 Neo4j 图谱（`03-graphrag.md`）。
- **尚未完成**：dify 工作流编排加分项。
- 大模型一律通过 **DeepSeek Chat API 接入**，本项目不本地部署任何 LLM；本地只有人脸与文本向量化两个小模型。

## 摄像头自动登录（2026-11-24）

登录页点击刷脸登录后先确认真实模型可用，再打开摄像头。视频就绪后自动截帧，
一次请求完成后间隔 1 秒重试，同一识别循环不并发请求，30 秒超时停止并关闭摄像头。
无人脸、关键点不合适、未匹配在页面内提示；网络异常、参数错误、账号不可用停止。
返回账号登录、密码登录、关闭摄像头、销毁组件时取消循环，迟到结果不再更新登录状态。
请求取消仅终止客户端等待，不能撤销服务器已经处理的认证。
注册/管理页保留原手动采集行为；本期不含活体检测，不需数据库迁移。

自动登录回归测试：在前端目录执行 node face-auto-login.test.cjs。
实际摄像头验收：权限拒绝、无人脸重试、本人登录、30 秒超时、返回账号登录、
网络断开后重试，以及人脸管理页拍照上传均需在浏览器中验证。

## 被动活体登录

点击刷脸登录后，自然看向摄像头即可。服务器在同一个会话中采集不同的画面，检查光照、
人脸位置和人脸一致性，并用 MiniFASNetV2 评分。默认至少需要 5 张不同的有效画面，
从首张到末张至少间隔 1.6 秒。活体平均分默认阈值为 0.85，身份比对仍沿用 SFace 原阈值。
画面中断时重新采集，活体不通过可重试或使用密码。原始画面只在内存处理。

默认权重路径为 `models/face/2.7_80x80_MiniFASNetV2.onnx`。该权重已随此分支提交，拉取代码即可获得。
如需重新下载，可从下方来源取得相同权重，放到同一位置后重启服务。缺少模型时，刷脸登录不可用。
SHA-256 为 `0cbe5caec95c31de9d2ef845cb85407d76aecd1b6a2c0e343f7d35306bfbccb8`。

- 许可证和上游版权声明见 models/face/MiniFASNetV2-LICENSE.txt。
- [权重来源与模型说明](https://github.com/QingHeYang/Silent-Face-Anti-Spoofing-onnx)
- [下载 ONNX 权重](https://raw.githubusercontent.com/QingHeYang/Silent-Face-Anti-Spoofing-onnx/main/onnx/2.7_80x80_MiniFASNetV2.onnx)

阈值为初始配置。现场验收使用已录入用户、打印照、手机屏幕照片和回放视频，
分别记录本人是否成功登录、替代画面是否被拒绝，并检查退出时摄像头是否关闭。
