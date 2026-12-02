package com.wms.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 / Swagger UI 配置（访问路径：/swagger-ui.html）
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI wmsOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Pressure WMS 接口文档")
                        .description("压力表仓储管理系统 REST API（覆盖采购/入库/质检/库存/领料审批/出库/追溯、人脸活体登录、RAG 知识库与 GraphRAG）")
                        .version("v1.0.0"));
    }
}
