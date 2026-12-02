package com.wms.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * MyBatis 配置类
 * 主要作用：指定 Mapper 接口扫描路径
 * 说明：已在启动类中用 @MapperScan 注解，此类为备用/扩展配置
 */
@Configuration
@MapperScan("com.wms.mapper")
public class MyBatisConfig {
    // 如果启动类已有 @MapperScan，此类可以为空
    // 留作后续扩展 MyBatis 插件（如分页插件）使用
}