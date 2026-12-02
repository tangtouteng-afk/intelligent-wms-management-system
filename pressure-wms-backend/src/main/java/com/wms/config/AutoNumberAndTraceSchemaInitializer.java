package com.wms.config;

import lombok.extern.log4j.Log4j2;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 自动编号与追溯全链路增量字段幂等初始化器（仅作用于当前配置的数据源 wms_ai）。
 *
 * <ul>
 *   <li>为 {@code pick_application} 幂等补齐 {@code prod_work_order_no}（生产工单号）并为历史申请平滑回填；</li>
 *   <li>为 {@code outbound_document} 幂等补齐 {@code customer_name}（客户名称），支撑销售出库与追溯链第6节点自动贯通。</li>
 * </ul>
 */
@Log4j2
public class AutoNumberAndTraceSchemaInitializer {

    public void migrate(Connection conn) throws SQLException {
            ensureColumn(conn, "pick_application", "prod_work_order_no",
                    "ALTER TABLE pick_application ADD COLUMN prod_work_order_no VARCHAR(64) DEFAULT NULL COMMENT '生产工单号'");
            ensureColumn(conn, "outbound_document", "customer_name",
                    "ALTER TABLE outbound_document ADD COLUMN customer_name VARCHAR(100) DEFAULT NULL COMMENT '客户名称'");

            backfillProdWorkOrderNo(conn);
    }

    private void ensureColumn(Connection conn, String table, String column, String alterSql) throws SQLException {
        String checkSql = "SELECT COUNT(*) FROM information_schema.columns "
                + "WHERE table_schema = DATABASE() AND table_name = ? AND column_name = ?";
        try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
            ps.setString(1, table);
            ps.setString(2, column);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && rs.getInt(1) > 0) {
                    return;
                }
            }
        }
        try (Statement st = conn.createStatement()) {
            st.executeUpdate(alterSql);
            log.info("已自动补齐数据库字段：{}.{}", table, column);
        }
    }

    private void backfillProdWorkOrderNo(Connection conn) throws SQLException {
        String sql = "UPDATE pick_application "
                + "SET prod_work_order_no = CASE "
                + "    WHEN work_order_no LIKE 'WO%' THEN work_order_no "
                + "    ELSE CONCAT('WO-', DATE_FORMAT(IFNULL(created_time, NOW()), '%Y%m%d'), '-', LPAD(application_id, 4, '0')) "
                + "END "
                + "WHERE prod_work_order_no IS NULL OR prod_work_order_no = ''";
        try (Statement st = conn.createStatement()) {
            int rows = st.executeUpdate(sql);
            if (rows > 0) {
                log.info("已为 {} 条历史领料申请平滑回填生产工单号", rows);
            }
        }
    }
}
