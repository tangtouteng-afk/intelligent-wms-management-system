package com.wms.graph;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 图数据库 Bean 装配（阶段2 任务3）。
 *
 * <p>换成别的图库时只改这一个方法；GraphService 与业务代码不感知具体实现。
 * 构造函数不建立连接，Neo4j 未启动也不会拖垮 Spring Boot 启动。</p>
 */
@Configuration
public class GraphEngineConfiguration {

    @Bean
    public GraphStore graphStore(GraphProperties properties) {
        return new Neo4jHttpGraphStore(properties);
    }
}
