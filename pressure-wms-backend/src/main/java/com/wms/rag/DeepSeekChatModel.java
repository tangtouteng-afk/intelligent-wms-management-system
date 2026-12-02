package com.wms.rag;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.log4j.Log4j2;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * DeepSeek Chat API（OpenAI 兼容协议）实现。生成端不本地部署任何大模型。
 *
 * <p>API Key 只从环境变量 DEEPSEEK_API_KEY / 本机 local-secrets.properties 注入，
 * 绝不写死在代码、配置或日志里。未配置 Key 时自动降级到 MockChatModel。</p>
 *
 * <p>使用 JDK 8 自带的 HttpURLConnection，与工程实际编译级别保持一致。</p>
 */
@Log4j2
public class DeepSeekChatModel implements ChatModel {

    private final RagProperties.Chat props;
    private final ChatModel fallback;
    private final ObjectMapper mapper = new ObjectMapper();

    public DeepSeekChatModel(RagProperties.Chat props) {
        this.props = props;
        this.fallback = new MockChatModel();
    }

    @Override
    public String mode() {
        return hasKey() ? "deepseek" : "deepseek-fallback";
    }

    private boolean hasKey() {
        return props.getApiKey() != null && !props.getApiKey().trim().isEmpty();
    }

    @Override
    public String chat(String system, String user) {
        if (!hasKey()) {
            return fallback.chat(system, user);
        }
        HttpURLConnection connection = null;
        try {
            List<Map<String, String>> messages = new ArrayList<>();
            messages.add(message("system", system));
            messages.add(message("user", user));

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", props.getModel());
            body.put("messages", messages);
            body.put("temperature", props.getTemperature());
            body.put("stream", false);
            byte[] payload = mapper.writeValueAsBytes(body);

            String endpoint = props.getBaseUrl().replaceAll("/$", "") + "/chat/completions";
            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(props.getTimeoutMs());
            connection.setRequestProperty("Content-Type", "application/json;charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("Authorization", "Bearer " + props.getApiKey().trim());
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload);
            }

            int status = connection.getResponseCode();
            String raw = readAll(status >= 200 && status < 300
                    ? connection.getInputStream() : connection.getErrorStream());
            if (status != 200) {
                log.error("DeepSeek 返回 HTTP {}，响应体已截断记录：{}", status,
                        raw.length() > 300 ? raw.substring(0, 300) : raw);
                throw new IllegalArgumentException("DeepSeek 接口返回 HTTP " + status);
            }
            JsonNode root = mapper.readTree(raw);
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.asText().trim().isEmpty()) {
                throw new IllegalArgumentException("DeepSeek 未返回有效回答");
            }
            return content.asText();
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (IOException e) {
            throw new IllegalArgumentException("DeepSeek 接口调用失败：" + e.getMessage(), e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static Map<String, String> message(String role, String content) {
        Map<String, String> item = new LinkedHashMap<>();
        item.put("role", role);
        item.put("content", content);
        return item;
    }

    private static String readAll(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        try (InputStream stream = in) {
            while ((count = stream.read(buffer)) != -1) {
                out.write(buffer, 0, count);
            }
        }
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    @Override
    public Map<String, Object> details() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", mode());
        info.put("provider", "DeepSeek Chat API（云端接入，非本地部署）");
        info.put("baseUrl", props.getBaseUrl());
        info.put("model", props.getModel());
        info.put("apiKeyConfigured", hasKey());
        info.put("fallback", !hasKey());
        return info;
    }
}
