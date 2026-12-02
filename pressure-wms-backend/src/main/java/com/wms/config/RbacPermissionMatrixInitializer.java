package com.wms.config;

import lombok.extern.log4j.Log4j2;
import java.util.HashSet;
import java.util.Set;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 精简 5 角色 RBAC 与事件生命周期权限分离幂等初始化器（仅作用于当前数据源 wms_ai）。
 *
 * <ul>
 *   <li>补齐细粒度生命周期权限码（入库上架、领料执行、库存调账、成品质检、出库确认等）；</li>
 *   <li>平滑合并历史冗余角色：{@code warehouse_admin -> storekeeper}、{@code finance -> employee}；</li>
 *   <li>首次建库时补齐 5 角色职责分离矩阵的 {@code role_permission}，消除历史越权残留。</li>
 * </ul>
 */
@Log4j2
public class RbacPermissionMatrixInitializer {

    public static final Map<String, String> REQUIRED_PERMISSIONS;
    public static final Map<String, List<String>> FIVE_ROLE_MATRIX;

    static {
        Map<String, String> perms = new LinkedHashMap<>();
        perms.put("purchase:order:approve", "采购订单-审核");
        perms.put("purchase:order:receive", "采购订单-到货收货");
        perms.put("purchase:inbound:qc", "入库单-来料质检");
        perms.put("purchase:inbound:store", "入库单-上架入库");
        perms.put("inventory:pick:execute", "领料单-执行发料");
        perms.put("inventory:pick:delete", "领料申请-删除");
        perms.put("inventory:stock:adjust", "库存-手工调整");
        perms.put("inventory:count:edit", "盘点-建单维护");
        perms.put("inventory:count:input", "盘点-实盘录入");
        perms.put("inventory:count:review", "盘点-审核调账");
        perms.put("inventory:trace:create", "追溯管理-新增维护");
        perms.put("inventory:trace:delete", "追溯管理-删除");
        perms.put("outbound:product:qc", "成品-质量检验");
        perms.put("outbound:manage:confirm", "出库单-确认出库");
        REQUIRED_PERMISSIONS = Collections.unmodifiableMap(perms);

        // 所有业务角色默认拥有除「用户/系统管理」外的全业务只读权限
        List<String> commonReadOnly = Arrays.asList(
                "basic:material:list",
                "basic:warehouse:list",
                "purchase:supplier:list",
                "purchase:order:list",
                "purchase:inbound:list",
                "inventory:stock:query",
                "inventory:pick:list",
                "inventory:trace:query",
                "outbound:product:list",
                "outbound:manage:list"
        );

        Map<String, List<String>> matrix = new LinkedHashMap<>();
        // 1. 采购员：全业务只读 + 供应商维护 + 采购订单制单/编辑/提交/收货
        matrix.put("purchaser", mergePerms(commonReadOnly,
                "purchase:supplier:create", "purchase:supplier:update",
                "purchase:order:create", "purchase:order:update", "purchase:order:receive"
        ));

        // 2. 仓管员：全业务只读 + 物料/仓库维护 + 采购收货 + 入库建单/上架 + 库存调账 + 领料审批/发料/删单 + 成品登记 + 出库建单/确认 + 追溯维护
        matrix.put("storekeeper", mergePerms(commonReadOnly,
                "basic:material:create", "basic:material:update",
                "basic:warehouse:edit",
                "purchase:order:receive",
                "purchase:inbound:create", "purchase:inbound:store",
                "inventory:stock:adjust",
                "inventory:count:edit", "inventory:count:input",
                "inventory:pick:approve", "inventory:pick:execute", "inventory:pick:delete",
                "inventory:trace:create",
                "outbound:product:create",
                "outbound:manage:create", "outbound:manage:confirm"
        ));

        // 3. 质检员：全业务只读 + 来料质检 + 成品质检 + 追溯维护
        matrix.put("qc_inspector", mergePerms(commonReadOnly,
                "purchase:inbound:qc",
                "outbound:product:qc",
                "inventory:trace:create"
        ));

        // 4. 普通员工（含财务/生产）：全业务只读 + 领料申请创建/提交
        matrix.put("employee", mergePerms(commonReadOnly,
                "inventory:pick:apply"
        ));
        FIVE_ROLE_MATRIX = Collections.unmodifiableMap(matrix);
    }

    private static List<String> mergePerms(List<String> base, String... extras) {
        java.util.LinkedHashSet<String> set = new java.util.LinkedHashSet<>(base);
        Collections.addAll(set, extras);
        return Collections.unmodifiableList(new java.util.ArrayList<>(set));
    }

    public void migrate(Connection conn) throws SQLException {
        boolean newInstallation;
        try (PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM user LIMIT 1"); ResultSet rs = ps.executeQuery()) {
            newInstallation = !rs.next();
        }
        Set<String> added = ensureRequiredPermissions(conn);
        migrateLegacyRole(conn, "warehouse_admin", "storekeeper");
        migrateLegacyRole(conn, "finance", "employee");
        Map<String, List<String>> roles = new LinkedHashMap<>(FIVE_ROLE_MATRIX);
        roles.put("admin", new java.util.ArrayList<>(REQUIRED_PERMISSIONS.keySet()));
        for (Map.Entry<String, List<String>> role : roles.entrySet()) {
            List<String> grants = new java.util.ArrayList<>(role.getValue());
            if (!newInstallation) grants.retainAll(added);
            if (!grants.isEmpty()) grantPermissions(conn, role.getKey(), grants);
        }
    }

    private Set<String> ensureRequiredPermissions(Connection conn) throws SQLException {
        Set<String> added = new HashSet<>();
        String checkSql = "SELECT COUNT(*) FROM permission WHERE perm_code = ?";
        String insertSql = "INSERT INTO permission (perm_code, perm_name, resource_type, parent_perm_id) VALUES (?, ?, 'button', NULL)";
        for (Map.Entry<String, String> entry : REQUIRED_PERMISSIONS.entrySet()) {
            boolean exists = false;
            try (PreparedStatement ps = conn.prepareStatement(checkSql)) {
                ps.setString(1, entry.getKey());
                try (ResultSet rs = ps.executeQuery()) {
                    exists = rs.next() && rs.getInt(1) > 0;
                }
            }
            if (!exists) {
                try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
                    ps.setString(1, entry.getKey());
                    ps.setString(2, entry.getValue());
                    ps.executeUpdate();
                    added.add(entry.getKey());
                    log.info("已新增生命周期权限码: {} ({})", entry.getKey(), entry.getValue());
                }
            }
        }
        return added;
    }

    private void migrateLegacyRole(Connection conn, String legacyRoleCode, String targetRoleCode) throws SQLException {
        Long legacyRoleId = findRoleId(conn, legacyRoleCode);
        Long targetRoleId = findRoleId(conn, targetRoleCode);
        if (legacyRoleId == null || targetRoleId == null) {
            return;
        }
        // 将旧角色下的用户平滑迁移至目标角色（避免主键/唯一约束冲突）
        String insertTargetUserRole = "INSERT IGNORE INTO user_role (user_id, role_id) "
                + "SELECT user_id, ? FROM user_role WHERE role_id = ?";
        try (PreparedStatement ps = conn.prepareStatement(insertTargetUserRole)) {
            ps.setLong(1, targetRoleId);
            ps.setLong(2, legacyRoleId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM user_role WHERE role_id = ?")) {
            ps.setLong(1, legacyRoleId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM role_permission WHERE role_id = ?")) {
            ps.setLong(1, legacyRoleId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM role WHERE role_id = ?")) {
            ps.setLong(1, legacyRoleId);
            ps.executeUpdate();
            log.info("已合并历史角色 {} -> {} 并清理冗余角色记录", legacyRoleCode, targetRoleCode);
        }
    }

    private void grantPermissions(Connection conn, String roleCode, List<String> permCodes) throws SQLException {
        Long roleId = findRoleId(conn, roleCode);
        if (roleId == null) {
            return;
        }
        String insertSql = "INSERT IGNORE INTO role_permission (role_id, perm_id) "
                + "SELECT ?, perm_id FROM permission WHERE perm_code = ?";
        try (PreparedStatement ps = conn.prepareStatement(insertSql)) {
            for (String permCode : permCodes) {
                ps.setLong(1, roleId);
                ps.setString(2, permCode);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private Long findRoleId(Connection conn, String roleCode) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement("SELECT role_id FROM role WHERE role_code = ?")) {
            ps.setString(1, roleCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : null;
            }
        }
    }
}
