package com.wms.workflow;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 阶段2 加分项：工作流编排配置，对应 application.yml 的 workflow.*。
 *
 * <p>mode=auto 时：配置了 Dify API Key 就走 Dify 工作流，否则走 Java 进程内的
 * 本地 DAG 编排；Dify 调用失败会自动降级到本地链路，演示不会中断。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "workflow")
public class WorkflowProperties {

    /** auto | local | dify */
    private String mode = "auto";

    private Dify dify = new Dify();

    @Data
    public static class Dify {
        /** Dify 云端或个人部署实例的 API 根地址（不含 /workflows/run） */
        private String baseUrl = "https://api.dify.ai/v1";
        /** 工作流应用的 API Key，从环境变量 / local-secrets.properties 注入 */
        private String apiKey = "";
        /** Dify 侧用于统计的终端用户标识 */
        private String user = "wms";
        private int timeoutMs = 60000;
    }
}
