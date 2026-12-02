# 阶段2 本地模型与密钥配置

> **一句话**：本项目**不本地部署大语言模型**。对话生成端一律通过 **DeepSeek Chat API** 接入；
> 本地只放两个「小模型」，用来把图片 / 文本变成向量，它们由 **ONNX Runtime Java 在 Spring Boot 进程内**
> 直接推理，不需要 Python、不需要独立服务、不需要 8000 端口。

## 一、为什么本地还会有模型文件

| 用途 | 模型 | 体积 | 为什么必须有 |
|---|---|---|---|
| 人脸检测 + 五点对齐（任务1） | OpenCV Zoo **YuNet** `face_detection_yunet_2023mar.onnx` | 0.23 MB | **必须**：SFace 只接受对齐后的人脸，缺了它任意图片都可能被判为同一人 |
| 人脸特征提取（任务1） | OpenCV Zoo **SFace** `face_recognition_sface_2021dec.onnx` | 38.7 MB | 刷脸登录需要把人脸变成 128 维向量 |
| 文本向量化（任务2） | **bge-small-zh-v1.5** 量化 ONNX（Xenova 导出） | 24.0 MB | **DeepSeek 官方不提供 embedding 接口**，RAG 检索必须自己把文档和问题变成向量 |
| 中文分词词表 | `vocab.txt`（BERT 中文词表，21128 条） | 110 KB | 纯 Java WordPiece 分词，替代 Python `transformers` |

这四个文件都是**权重/字典**，不是可对话的大模型，也不构成一次「本地部署服务」。

## 二、目录结构（不进 Git）

```
wms-vscode/
└── models/
    ├── face/
    │   ├── yunet.onnx                 #    232,589 字节（检测 + 五点关键点）
    │   └── sface.onnx                 # 38,696,353 字节（128 维特征）
    └── rag/
        ├── bge-small-zh-v1.5.onnx     # 24,010,842 字节（量化版）
        └── vocab.txt                  #    109,540 字节
```

`.gitignore` 已忽略 `models/`、`*.onnx`、`*.bin`、`*.safetensors`，**不要提交权重文件**。
每位组员克隆分支后按下面命令自行下载一次即可。

## 三、下载命令（Git Bash）

```bash
cd /d/wms/wms-vscode
mkdir -p models/face models/rag

# 人脸：OpenCV Zoo（GitHub LFS）。若单连接反复在 7~8 MB 处断开，改用下面的备用源。
curl -L --retry 3 -o models/face/sface.onnx \
  https://media.githubusercontent.com/media/opencv/opencv_zoo/main/models/face_recognition_sface/face_recognition_sface_2021dec.onnx

# 备用源（同一份权重，hf-mirror 镜像的官方 opencv 仓库）
# curl -L --retry 3 -o models/face/sface.onnx \
#   https://hf-mirror.com/opencv/face_recognition_sface/resolve/main/face_recognition_sface_2021dec.onnx

# 人脸检测 + 五点关键点（YuNet，232 KB，同一个 hf-mirror 官方仓库）
curl -L --retry 3 -o models/face/yunet.onnx \
  https://hf-mirror.com/opencv/face_detection_yunet/resolve/main/face_detection_yunet_2023mar.onnx

# 中文向量模型：Xenova 量化 ONNX（hf-mirror 国内可访问）
curl -L --retry 3 -o models/rag/bge-small-zh-v1.5.onnx \
  https://hf-mirror.com/Xenova/bge-small-zh-v1.5/resolve/main/onnx/model_quantized.onnx

# 词表
curl -L --retry 3 -o models/rag/vocab.txt \
  https://hf-mirror.com/Xenova/bge-small-zh-v1.5/resolve/main/vocab.txt
```

网络中断导致文件不完整时，先用断点续传重跑：`curl -L -C - --retry 5 -o <文件> <URL>`。

> GitHub LFS 对单连接大文件不友好（本机实测常在 7~8 MB 处被重置），但**支持 HTTP Range**。
> 若续传也失败，可按 2 MB 一段并发下载再拼接（服务端返回 `206 Partial Content`）：
>
> ```bash
> curl -H "Range: bytes=0-2097151" -o part0 <GitHub-LFS-URL>
> curl -H "Range: bytes=2097152-4194303" -o part1 <GitHub-LFS-URL>
> # ……直到 38696353 字节，最后 cat part* > models/face/sface.onnx
> ```
>
> **务必按第四节的字节数校验**：文件只有几百 KB / 几 MB 时多半是截断文件或 HTML 错误页，
> 此时 ONNX 会报 `ORT_FAIL ... system error number 13`，`/face/status` 显示 `ready=false`。

## 四、校验

```bash
ls -l models/face/yunet.onnx models/face/sface.onnx \
      models/rag/bge-small-zh-v1.5.onnx models/rag/vocab.txt
# yunet.onnx              232,589
# sface.onnx           38,696,353
# bge-small-zh-v1.5.onnx 24,010,842
# vocab.txt                109,540（约 21128 行）
```

文件大小远小于上述值，说明下载到了 LFS 指针或 HTML 错误页，需要重新下载。
启动后端后还要看两个状态接口的 `ready` 字段：

```bash
curl http://localhost:8080/api/face/status     # ready && detectorReady 都要为 true
curl http://localhost:8080/api/rag/status      # rag.embedding.ready（需登录）
```

## 五、DeepSeek API Key（唯一需要配的密钥）

在 `pressure-wms-backend/src/main/resources/local-secrets.properties`（该文件已被 gitignore）里加一行：

```properties
WMS_DB_PASSWORD=你的MySQL密码
DEEPSEEK_API_KEY=sk-你的DeepSeekKey
```

或者只设环境变量 `DEEPSEEK_API_KEY` 再启动后端。**不要写进 `application.yml`、代码或提交记录。**
`application.yml` 里的 `rag.chat.api-key: ${DEEPSEEK_API_KEY:}` 只做占位注入。
模板见 `docs/stage2/local-secrets.example.properties`。

未配置 Key 时 `rag.chat.mode` 显示为 `deepseek-fallback`，问答端自动切换为离线抽取式回答，
界面、检索、引用、会话功能全部照常可用，方便没网/没 Key 的机器演示。

## 六、模式开关与降级行为

| 配置 | 默认值 | 缺失时行为 |
|---|---|---|
| `FACE_ENGINE_MODE` | `local` | SFace 或 YuNet 缺失 → `local-fallback`，退化为图片字节哈希；`/face/status` 返回 `ready=false` 与原因 |
| `FACE_REQUIRE_DETECTION` | `true` | 强制先检测人脸；设为 `false` 会退回「整图居中裁剪」，**任意图片可能通过刷脸，仅限离线调试** |
| `RAG_EMBEDDING_MODE` | `local` | 模型/词表缺失 → `local-fallback`，退化为中文字符 n-gram 词哈希检索 |
| `RAG_CHAT_MODE` | `deepseek` | 无 API Key → `deepseek-fallback`，离线抽取式回答 |

三者都**不会导致后端启动失败**，也不会静默假装成功：状态接口会明确写出降级原因。

切换向量化实现后，已入库向量的语义空间会变化，需要在知识库页面对每份文档点「重建」，
或调用 `POST /api/rag/reindex`（请求体带 `id`）。

## 七、常见问题

- **onnxruntime 依赖很大**（约 83 MB，内含各平台 native 库），首次 `mvn compile` 会下载一次，属正常现象。
- **Java 版本**：项目实际以 `-source 8` 编译，新增代码全部是 Java 8 语法；
  ONNX Runtime 1.16.3 的字节码同样是 Java 8（major 52），在 JDK 17 上运行无冲突。
- **模型路径**：`ModelPathResolver` 会同时尝试「工作区根目录」和「后端模块目录」两种相对位置，
  VSCode 从哪一层启动都能找到；也可在 `application.yml` 里写绝对路径。
- **SFace 精度**：已按官方流程做 YuNet 检测 + 五点相似变换对齐，摄像头连续抓拍可直接识别；
  纯 Java 实现（无 OpenCV native）。检测阈值 `FACE_DETECTION_THRESHOLD` 默认 0.6，
  实测正面人脸约 0.91、非人脸图片约 0.002；未检测到人脸时刷脸登录返回 401 而不是误放行。
