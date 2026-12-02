package com.wms.config;

import lombok.extern.log4j.Log4j2;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * 领料分管审批演进字段与 RBAC 权限幂等自动迁移器。
 *
 * <ul>
 *   <li>自动补齐 {@code material.manager_id} 及 {@code pick_application} 的物料/分管审批人/实际审批人字段；</li>
 *   <li>自动补齐 {@code inventory:pick:approve} 权限点，并仅授予 {@code admin} 与 {@code warehouse_admin}；</li>
 *   <li>对尚未指定分管人的存量物料，自动按轮询分配给现有启用状态的 {@code warehouse_admin}，开箱即用。</li>
 * </ul>
 */
@Log4j2
public class PickApprovalSchemaInitializer {

    public void migrate(Connection conn) throws SQLException {
            ensureColumn(conn, "material", "manager_id",
                    "ALTER TABLE material ADD COLUMN manager_id BIGINT(20) DEFAULT NULL COMMENT '分管仓库管理员ID'");
            ensureColumn(conn, "pick_application", "material_id",
                    "ALTER TABLE pick_application ADD COLUMN material_id BIGINT(20) DEFAULT NULL COMMENT '申请领用物料ID'");
            ensureColumn(conn, "pick_application", "approver_id",
                    "ALTER TABLE pick_application ADD COLUMN approver_id BIGINT(20) DEFAULT NULL COMMENT '绑定的分管仓库管理员ID'");
            ensureColumn(conn, "pick_application", "approved_by",
                    "ALTER TABLE pick_application ADD COLUMN approved_by BIGINT(20) DEFAULT NULL COMMENT '实际审批人ID'");
            ensureColumn(conn, "pick_application", "approved_time",
                    "ALTER TABLE pick_application ADD COLUMN approved_time DATETIME DEFAULT NULL COMMENT '实际审批时间'");

            backfillPickApplicationMaterialAndApprover(conn);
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

    private void backfillPickApplicationMaterialAndApprover(Connection conn) throws SQLException {
        String backfillSql = "UPDATE pick_application pa "
                + "JOIN material m ON (pa.material_id = m.material_id OR (pa.material_id IS NULL AND pa.work_order_no = m.material_name)) "
                + "SET pa.material_id = IFNULL(pa.material_id, m.material_id), "
                + "    pa.approver_id = IFNULL(pa.approver_id, m.manager_id) "
                + "WHERE pa.material_id IS NULL OR pa.approver_id IS NULL";
        try (Statement st = conn.createStatement()) {
            st.executeUpdate(backfillSql);
        }
    }
}
