package com.wms.face;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * 调用独立算法服务的实现（Java 主工程 + 外部算法服务方案）。
 *
 * <p>约定算法服务接口：POST {url}/api/face/extract，
 * 请求 {"image": base64}，响应 {"code":200,"data":{"embedding":[...]}}。
 * 算法侧只做纯计算，用户体系、向量持久化与登录态仍全部由本 Java 工程负责。</p>
 *
 * <p>使用 JDK 8 自带的 HttpURLConnection，不引入额外依赖，
 * 与项目实际编译级别（-source 8）保持一致。</p>
 */
public class HttpFaceEngine implements FaceEngine {

    private final FaceProperties props;
    private final ObjectMapper mapper = new ObjectMapper();

    public HttpFaceEngine(FaceProperties props) {
        this.props = props;
    }

    @Override
    public String mode() {
        return "http";
    }

    @Override
    public float[] extract(byte[] image) {
        if (image == null || image.length == 0) {
            throw new IllegalArgumentException("图片为空");
        }
        HttpURLConnection conn = null;
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("image", Base64.getEncoder().encodeToString(image));
            byte[] payload = mapper.writeValueAsBytes(body);

            String endpoint = props.getUrl().replaceAll("/$", "") + "/api/face/extract";
            conn = (HttpURLConnection) new URL(endpoint).openConnection();
            conn.setRequestMethod("POST");
            conn.setDoOutput(true);
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(20000);
            conn.setRequestProperty("Content-Type", "application/json;charset=UTF-8");
            conn.setRequestProperty("X-Service-Token",
                    props.getToken() == null ? "" : props.getToken());

            try (OutputStream os = conn.getOutputStream()) {
                os.write(payload);
            }

            int status = conn.getResponseCode();
            if (status != 200) {
                throw new IllegalArgumentException("算法服务返回 HTTP " + status);
            }
            JsonNode root = mapper.readTree(readAll(conn.getInputStream()));
            if (root.path("code").asInt() != 200) {
                throw new IllegalArgumentException("算法服务错误：" + root.path("msg").asText("未知"));
            }
            JsonNode arr = root.path("data").path("embedding");
            if (!arr.isArray() || arr.size() == 0) {
                throw new IllegalArgumentException("算法服务未返回有效特征向量");
            }
            float[] vector = new float[arr.size()];
            for (int i = 0; i < arr.size(); i++) {
                vector[i] = (float) arr.get(i).asDouble();
            }
            return vector;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (IOException e) {
            throw new IllegalArgumentException("人脸算法服务不可用：" + e.getMessage(), e);
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[4096];
        int n;
        try (InputStream stream = in) {
            while ((n = stream.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        }
        return out.toByteArray();
    }
}
