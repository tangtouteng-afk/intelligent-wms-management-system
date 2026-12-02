package com.wms.rag;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 对话生成端抽象层。任务二要求「API 接入大模型」：默认 DeepSeek Chat API，
 * 未配置 API Key 时降级为离线抽取式回答，保证界面与链路始终可演示。
 */
public interface ChatModel {

    String mode();

    /** @param system 系统提示词（角色、引用格式、隐私边界） @param user 已拼接检索资料的用户提示词 */
    String chat(String system, String user);

    default Map<String, Object> details() {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("mode", mode());
        return info;
    }
}
