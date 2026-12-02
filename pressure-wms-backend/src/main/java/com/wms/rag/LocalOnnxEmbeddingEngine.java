package com.wms.rag;

import ai.onnxruntime.NodeInfo;
import ai.onnxruntime.OnnxJavaType;
import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxTensorLike;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;
import com.wms.ai.ModelPathResolver;
import lombok.extern.log4j.Log4j2;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 阶段2 任务2「local」实现：ONNX Runtime Java 进程内加载 bge-small-zh-v1.5 量化模型。
 *
 * <p>这是把文本变成向量的小模型（24MB），不是要本地部署的大模型；
 * 对话生成端始终走 DeepSeek Chat API。整个推理在 Spring Boot 进程内完成，
 * 不需要 Python、不需要 Chroma 服务、不需要额外端口。</p>
 *
 * <p>模型输入名 / 输出名 / 张量 dtype / 维度均运行时自动探测，
 * 换成同结构的中文 embedding ONNX 模型时只改配置即可。</p>
 *
 * <p>模型或词表缺失时按 rag.embedding.allow-hash-fallback 降级到词哈希引擎，
 * /api/rag/status 会明确显示降级原因。</p>
 */
@Log4j2
public class LocalOnnxEmbeddingEngine implements EmbeddingEngine {

    private final RagProperties.Embedding props;
    private final EmbeddingEngine fallback;

    private OrtEnvironment env;
    private OrtSession session;
    private WordPieceTokenizer tokenizer;
    private Set<String> inputNames;
    private String outputName;
    private int outputRank = 3;
    private int seqLength;
    private int dimension = 512;
    private boolean int64Inputs = true;
    private Path modelPath;
    private String detail = "未初始化";

    public LocalOnnxEmbeddingEngine(RagProperties.Embedding props) {
        this.props = props;
        this.fallback = props.isAllowHashFallback()
                ? new HashingEmbeddingEngine(props.getHashDimension()) : null;
        init();
    }

    private void init() {
        Path model = ModelPathResolver.resolve(props.getModelPath());
        Path vocab = ModelPathResolver.resolve(props.getVocabPath());
        if (model == null || vocab == null) {
            detail = "模型或词表缺失：model=" + props.getModelPath() + ", vocab=" + props.getVocabPath()
                    + "（见 docs/stage2/MODELS.md）";
            log.warn("RAG 向量化降级：{}", detail);
            return;
        }
        try {
            env = OrtEnvironment.getEnvironment();
            session = env.createSession(model.toString());
            inputNames = session.getInputNames();
            Map<String, NodeInfo> infos = session.getInputInfo();
            NodeInfo idsInfo = infos.get("input_ids");
            if (idsInfo != null && idsInfo.getInfo() instanceof TensorInfo) {
                TensorInfo tensor = (TensorInfo) idsInfo.getInfo();
                int64Inputs = tensor.type == OnnxJavaType.INT64;
                long[] shape = tensor.getShape();
                if (shape != null && shape.length > 1 && shape[1] > 0) {
                    seqLength = (int) Math.min(shape[1], props.getMaxSeqLength());
                }
            }
            if (seqLength <= 0) {
                seqLength = props.getMaxSeqLength();
            }

            Set<String> outputs = session.getOutputNames();
            outputName = pickOutput(outputs);
            NodeInfo outputInfo = session.getOutputInfo().get(outputName);
            if (outputInfo != null && outputInfo.getInfo() instanceof TensorInfo) {
                long[] shape = ((TensorInfo) outputInfo.getInfo()).getShape();
                outputRank = shape == null ? 3 : shape.length;
                if (outputRank == 2 && shape != null && shape.length > 1 && shape[1] > 0) {
                    dimension = (int) shape[1];
                } else if (outputRank == 3 && shape != null && shape.length > 2 && shape[2] > 0) {
                    dimension = (int) shape[2];
                }
            }

            tokenizer = new WordPieceTokenizer(vocab, seqLength);
            modelPath = model;
            detail = "已加载 " + model + "，词表 " + tokenizer.getVocabSize() + " 条，"
                    + "seq=" + seqLength + "，dim=" + dimension + "，输入=" + inputNames + "，输出=" + outputs;
            log.info("RAG 向量化 local 模式就绪：{}", detail);
        } catch (Exception e) {
            session = null;
            detail = "模型加载失败：" + e.getMessage();
            log.error("RAG 向量化降级：{}", detail, e);
        }
    }

    private static String pickOutput(Set<String> outputs) {
        String[] preferred = {"last_hidden_state", "sentence_embedding", "pooler_output"};
        for (String name : preferred) {
            if (outputs.contains(name)) {
                return name;
            }
        }
        return outputs.iterator().next();
    }

    @Override
    public String mode() {
        return session != null ? "local" : "local-fallback";
    }

    @Override
    public int dimension() {
        return dimension;
    }

    @Override
    public float[] embed(String text) {
        if (session == null) {
            if (fallback != null) {
                return fallback.embed(text);
            }
            throw new IllegalArgumentException("本地向量模型不可用：" + detail);
        }
        WordPieceTokenizer.Tokenized tokens = tokenizer.tokenize(text);
        List<OnnxTensor> tensors = new ArrayList<>();
        try {
            Map<String, OnnxTensorLike> feeds = new HashMap<>();
            if (inputNames.contains("input_ids")) {
                OnnxTensor tensor = makeTensor(tokens.inputIds);
                tensors.add(tensor);
                feeds.put("input_ids", tensor);
            }
            if (inputNames.contains("attention_mask")) {
                OnnxTensor tensor = makeTensor(tokens.attentionMask);
                tensors.add(tensor);
                feeds.put("attention_mask", tensor);
            }
            if (inputNames.contains("token_type_ids")) {
                OnnxTensor tensor = makeTensor(tokens.tokenTypeIds);
                tensors.add(tensor);
                feeds.put("token_type_ids", tensor);
            }
            if (feeds.isEmpty()) {
                throw new IllegalArgumentException("模型输入名无法识别：" + inputNames);
            }
            try (OrtSession.Result result = session.run(feeds)) {
                OnnxValue value = result.get(outputName).orElse(result.get(0));
                FloatBuffer buffer = ((OnnxTensor) value).getFloatBuffer();
                float[] all = new float[buffer.remaining()];
                buffer.get(all);
                return VectorCodec.normalize(pool(all, tokens.length));
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("本地向量推理失败：" + e.getMessage(), e);
        } finally {
            for (OnnxTensor tensor : tensors) {
                tensor.close();
            }
        }
    }

    private OnnxTensor makeTensor(long[] values) throws OrtException {
        long[] shape = {1, values.length};
        if (int64Inputs) {
            return OnnxTensor.createTensor(env, LongBuffer.wrap(values), shape);
        }
        int[] ints = new int[values.length];
        for (int i = 0; i < values.length; i++) {
            ints[i] = (int) values[i];
        }
        return OnnxTensor.createTensor(env, IntBuffer.wrap(ints), shape);
    }

    /** last_hidden_state: [1, seq, hidden] → 按有效 token 做 mean pooling；句向量输出则直接取用 */
    private float[] pool(float[] all, int realTokens) {
        if (outputRank == 3 && seqLength > 0 && all.length % seqLength == 0) {
            int hidden = all.length / seqLength;
            dimension = hidden;
            int count = Math.max(1, Math.min(realTokens, seqLength));
            float[] vector = new float[hidden];
            for (int token = 0; token < count; token++) {
                for (int h = 0; h < hidden; h++) {
                    vector[h] += all[token * hidden + h];
                }
            }
            for (int h = 0; h < hidden; h++) {
                vector[h] /= count;
            }
            return vector;
        }
        dimension = all.length;
        float[] vector = new float[all.length];
        System.arraycopy(all, 0, vector, 0, all.length);
        return vector;
    }

    @Override
    public Map<String, Object> details() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", mode());
        info.put("ready", session != null);
        info.put("modelPath", modelPath == null ? null : modelPath.toString());
        info.put("detail", detail);
        info.put("dimension", dimension);
        info.put("maxSeqLength", seqLength);
        info.put("fallback", session == null && fallback != null);
        if (session == null && fallback != null) {
            info.put("fallbackMode", fallback.mode());
            info.put("fallbackDimension", fallback.dimension());
        }
        return info;
    }
}
