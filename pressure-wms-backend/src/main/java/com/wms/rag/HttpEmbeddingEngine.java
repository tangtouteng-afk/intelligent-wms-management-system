package com.wms.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 可插拔实现：调用外部 embedding 服务（OpenAI 兼容服务或自建 Python 服务）。
 *
 * <p>约定：POST {url}/api/embedding，请求 {"text":"..."}，
 * 响应 {"code":200,"data":{"embedding":[...]}}。默认不使用该模式，
 * 保留它只是为了演示「算法层可插拔、业务代码无需改动」。</p>
 */
public class HttpEmbeddingEngine implements EmbeddingEngine {

    private final RagProperties.Embedding props;
    private final ObjectMapper mapper = new ObjectMapper();
    private int dimension = 512;

    public HttpEmbeddingEngine(RagProperties.Embedding props) {
        this.props = props;
    }

    @Override
    public String mode() {
        return "http";
    }

    @Override
    public int dimension() {
        return dimension;
    }

    @Override
    public float[] embed(String text) {
        HttpURLConnection connection = null;
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("text", text == null ? "" : text);
            byte[] payload = mapper.writeValueAsBytes(body);
            String endpoint = props.getUrl().replaceAll("/$", "") + "/api/embedding";
            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setConnectTimeout(3000);
            connection.setReadTimeout(15000);
            connection.setRequestProperty("Content-Type", "application/json;charset=UTF-8");
            connection.setRequestProperty("X-Service-Token", props.getToken() == null ? "" : props.getToken());
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload);
            }
            if (connection.getResponseCode() != 200) {
                throw new IllegalArgumentException("向量服务返回 HTTP " + connection.getResponseCode());
            }
            JsonNode root = mapper.readTree(readAll(connection.getInputStream()));
            JsonNode array = root.path("data").path("embedding");
            if (!array.isArray() || array.size() == 0) {
                throw new IllegalArgumentException("向量服务未返回有效 embedding");
            }
            float[] vector = new float[array.size()];
            for (int i = 0; i < array.size(); i++) {
                vector[i] = (float) array.get(i).asDouble();
            }
            dimension = vector.length;
            return VectorCodec.normalize(vector);
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (IOException e) {
            throw new IllegalArgumentException("向量服务不可用：" + e.getMessage(), e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        try (InputStream stream = in) {
            while ((count = stream.read(buffer)) != -1) {
                out.write(buffer, 0, count);
            }
        }
        return out.toByteArray();
    }
}
