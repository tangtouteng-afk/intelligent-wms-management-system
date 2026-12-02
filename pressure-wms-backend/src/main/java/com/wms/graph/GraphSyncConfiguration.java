package com.wms.graph;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 启用图谱同步定时任务。
 *
 * <p>任务表 {@code kg_sync_job} 由 Flyway 迁移 {@code V4__stage2_ai_tables.sql} 统一创建，
 * 不在启动时额外执行建表脚本，避免与 Flyway 形成双重表结构来源。</p>
 */
@Configuration
@EnableScheduling
public class GraphSyncConfiguration {
}
