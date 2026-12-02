package com.wms.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dify Workflow 适配器（阶段2 加分项）。
 *
 * <p>WMS 侧保留「私有知识库检索 + 用户隔离 + 图谱事实」这些隐私相关节点，
 * 把拼好的上下文交给 Dify 工作流做提示词编排与大模型生成。
 * 这样既用上了 dify 的编排能力，又不会把其它用户的资料上传给第三方。</p>
 *
 * <p>接口：POST {baseUrl}/workflows/run，response_mode=blocking，
 * inputs 包含 query / context / system / mode / owner；取 data.outputs.answer。</p>
 */
@Log4j2
@Component
@RequiredArgsConstructor
public class DifyWorkflowClient {

    private final WorkflowProperties props;
    private final ObjectMapper mapper = new ObjectMapper();

    public boolean configured() {
        String key = props.getDify().getApiKey();
        return key != null && !key.trim().isEmpty();
    }

    public Map<String, Object> details() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("configured", configured());
        info.put("baseUrl", props.getDify().getBaseUrl());
        info.put("user", props.getDify().getUser());
        info.put("endpoint", props.getDify().getBaseUrl() + "/workflows/run");
        info.put("inputs", new String[]{"query", "context", "system", "mode", "owner"});
        info.put("note", configured()
                ? "已配置 Dify 工作流 API Key，auto 模式下由 Dify 生成"
                : "未配置 DIFY_API_KEY，auto 模式自动使用本地 DAG 编排");
        return info;
    }

    /**
     * @param system    WMS 侧生成的系统提示词（隐私边界、引用格式）
     * @param user      已拼好资料与图谱事实的用户提示词
     * @param question  原始问题（单独传给 Dify 的 query 变量）
     */
    public String generate(String system, String user, String question, String mode, Long ownerId) {
        if (!configured()) {
            throw new IllegalStateException("未配置 DIFY_API_KEY");
        }
        HttpURLConnection connection = null;
        try {
            Map<String, Object> inputs = new LinkedHashMap<>();
            inputs.put("query", question);
            inputs.put("context", user);
            inputs.put("system", system);
            inputs.put("mode", mode);
            inputs.put("owner", String.valueOf(ownerId));

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("inputs", inputs);
            body.put("response_mode", "blocking");
            body.put("user", props.getDify().getUser());

            String endpoint = trimSlash(props.getDify().getBaseUrl()) + "/workflows/run";
            connection = (HttpURLConnection) new URL(endpoint).openConnection();
            connection.setRequestMethod("POST");
            connection.setDoOutput(true);
            connection.setConnectTimeout(props.getDify().getTimeoutMs());
            connection.setReadTimeout(props.getDify().getTimeoutMs());
            connection.setRequestProperty("Content-Type", "application/json;charset=UTF-8");
            connection.setRequestProperty("Authorization", "Bearer " + props.getDify().getApiKey().trim());
            byte[] payload = mapper.writeValueAsBytes(body);
            try (OutputStream out = connection.getOutputStream()) {
                out.write(payload);
            }

            int code = connection.getResponseCode();
            String raw = readAll(code >= 400 ? connection.getErrorStream() : connection.getInputStream());
            if (code < 200 || code >= 300) {
                throw new IllegalStateException("Dify HTTP " + code + "：" + abbreviate(raw));
            }
            Map<String, Object> response = mapper.readValue(raw,
                    new com.fasterxml.jackson.core.type.TypeReference<Map<String, Object>>() {});
            Map<String, Object> data = asMap(response.get("data"));
            String status = data.get("status") == null ? "" : data.get("status").toString();
            if (!status.isEmpty() && !"succeeded".equalsIgnoreCase(status)) {
                throw new IllegalStateException("Dify 工作流未成功：" + status + " " + abbreviate(raw));
            }
            Map<String, Object> outputs = asMap(data.get("outputs"));
            String answer = firstText(outputs, "answer", "text", "output", "result", "content");
            if (answer == null || answer.trim().isEmpty()) {
                // 有些工作流把结果直接放在 data.outputs 之外，兜底再找一层
                answer = firstText(response, "answer", "text", "output", "result");
            }
            if (answer == null || answer.trim().isEmpty()) {
                throw new IllegalStateException("Dify 返回中找不到 answer/text 输出：" + abbreviate(raw));
            }
            return answer.trim();
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("调用 Dify 工作流失败：" + e.getMessage(), e);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map ? (Map<String, Object>) value : new LinkedHashMap<>();
    }

    private static String firstText(Map<String, Object> map, String... keys) {
        for (String key : keys) {
            Object value = map.get(key);
            if (value == null) {
                continue;
            }
            if (value instanceof String && !((String) value).trim().isEmpty()) {
                return (String) value;
            }
            if (value instanceof List) {
                StringBuilder builder = new StringBuilder();
                for (Object item : (List<?>) value) {
                    if (item != null) {
                        builder.append(item);
                    }
                }
                if (builder.length() > 0) {
                    return builder.toString();
                }
            }
        }
        return null;
    }

    private static String trimSlash(String url) {
        String value = url == null ? "https://api.dify.ai/v1" : url.trim();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return value;
    }

    private static String abbreviate(String text) {
        if (text == null) {
            return "";
        }
        String clean = text.replaceAll("\\s+", " ");
        return clean.length() > 260 ? clean.substring(0, 260) + "..." : clean;
    }

    private static String readAll(InputStream in) throws Exception {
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
}
