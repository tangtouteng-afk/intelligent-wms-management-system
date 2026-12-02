package com.wms.rag;

/** 向量序列化 / 归一化 / 余弦相似度，供人脸与 RAG 共用。 */
public final class VectorCodec {

    private VectorCodec() {
    }

    /** 逗号分隔的字符串，写入 MySQL LONGTEXT；不依赖任何向量数据库插件 */
    public static String join(float[] vector) {
        if (vector == null) {
            return "";
        }
        StringBuilder builder = new StringBuilder(vector.length * 12);
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(vector[i]);
        }
        return builder.toString();
    }

    public static float[] parse(String text) {
        if (text == null || text.trim().isEmpty()) {
            return new float[0];
        }
        String[] parts = text.split(",");
        float[] vector = new float[parts.length];
        for (int i = 0; i < parts.length; i++) {
            vector[i] = Float.parseFloat(parts[i].trim());
        }
        return vector;
    }

    public static float[] normalize(float[] vector) {
        double sum = 0.0;
        for (float value : vector) {
            sum += value * value;
        }
        double norm = Math.sqrt(sum);
        if (norm <= 0.0) {
            return vector;
        }
        for (int i = 0; i < vector.length; i++) {
            vector[i] = (float) (vector[i] / norm);
        }
        return vector;
    }

    /** 向量已归一化时为点积；维度不一致直接返回 0 */
    public static double cosine(float[] a, float[] b) {
        if (a == null || b == null || a.length != b.length || a.length == 0) {
            return 0.0;
        }
        double dot = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
        }
        return dot;
    }
}
