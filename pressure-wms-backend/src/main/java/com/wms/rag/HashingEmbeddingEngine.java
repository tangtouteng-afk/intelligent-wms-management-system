package com.wms.rag;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 零依赖兜底向量化：中文字符 unigram / bigram + 英文单词的词袋哈希（hashing trick）。
 *
 * <p>不是语义模型，但同词/同字命中时余弦相似度明显升高，可在没有 ONNX 权重、
 * 也没有额外 API Key 的机器上完整演示「上传 → 分块 → 向量入库 → 检索 → 大模型回答」链路。</p>
 *
 * <p>使用 String.hashCode（JVM 规范保证一致），因此写入 MySQL 的向量在重启后仍可比较。</p>
 */
public class HashingEmbeddingEngine implements EmbeddingEngine {

    private static final Pattern ASCII_WORD = Pattern.compile("[a-z0-9_]+");

    private final int dimension;

    public HashingEmbeddingEngine(int dimension) {
        this.dimension = dimension > 0 ? dimension : 512;
    }

    @Override
    public String mode() {
        return "hash";
    }

    @Override
    public int dimension() {
        return dimension;
    }

    @Override
    public float[] embed(String text) {
        float[] vector = new float[dimension];
        if (text == null || text.isEmpty()) {
            return vector;
        }
        String lower = text.toLowerCase(Locale.ROOT);
        Matcher matcher = ASCII_WORD.matcher(lower);
        while (matcher.find()) {
            add(vector, "w:" + matcher.group());
        }
        StringBuilder cjk = new StringBuilder();
        for (int i = 0; i < lower.length(); i++) {
            char c = lower.charAt(i);
            if (isCjk(c)) {
                cjk.append(c);
            }
        }
        for (int i = 0; i < cjk.length(); i++) {
            add(vector, "c:" + cjk.charAt(i));
            if (i + 1 < cjk.length()) {
                add(vector, "b:" + cjk.charAt(i) + cjk.charAt(i + 1));
            }
        }
        return VectorCodec.normalize(vector);
    }

    private static void add(float[] vector, String token) {
        int hash = token.hashCode();
        int index = (hash & Integer.MAX_VALUE) % vector.length;
        vector[index] += hash < 0 ? -1.0f : 1.0f;
    }

    private static boolean isCjk(char c) {
        return (c >= '\u4e00' && c <= '\u9fff') || (c >= '\u3400' && c <= '\u4dbf');
    }

    @Override
    public Map<String, Object> details() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", mode());
        info.put("dimension", dimension());
        info.put("note", "词哈希兜底：只做关键词匹配，不具备语义检索能力");
        return info;
    }
}
