package com.wms.security;

import com.wms.config.RbacPermissionMatrixInitializer;
import com.wms.controller.InboundController;
import com.wms.controller.InventoryController;
import com.wms.controller.OutboundController;
import com.wms.controller.PickController;
import com.wms.controller.ProductController;
import com.wms.controller.PurchaseOrderController;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 精简 5 角色 RBAC 矩阵与事件生命周期接口权限隔离单元测试。
 */
class RbacFiveRoleLifecycleTest {

    @Test
    void testFiveRoleMatrixSeparationOfDuties() {
        Map<String, List<String>> matrix = RbacPermissionMatrixInitializer.FIVE_ROLE_MATRIX;
        assertEquals(4, matrix.size(), "非超管业务角色应精简为 4 个（加上 admin 共 5 角色）");
        assertFalse(matrix.containsKey("warehouse_admin"));
        assertFalse(matrix.containsKey("finance"));

        // 所有业务角色默认拥有除用户/系统外的全业务只读权，但均无用户管理查看权
        for (List<String> perms : matrix.values()) {
            assertTrue(perms.contains("basic:material:list"));
            assertTrue(perms.contains("purchase:order:list"));
            assertTrue(perms.contains("inventory:pick:list"));
            assertTrue(perms.contains("outbound:manage:list"));
            assertFalse(perms.contains("basic:user:list"));
        }

        // 1. 采购员：只能买/收，不能审采购单、不能入库上架、不能领料、不能质检
        List<String> purchaser = matrix.get("purchaser");
        assertTrue(purchaser.contains("purchase:order:create"));
        assertTrue(purchaser.contains("purchase:order:receive"));
        assertFalse(purchaser.contains("purchase:order:approve"));
        assertFalse(purchaser.contains("purchase:inbound:store"));
        assertFalse(purchaser.contains("inventory:pick:apply"));
        assertFalse(purchaser.contains("purchase:inbound:qc"));

        // 2. 仓管员：负责入库建单/上架、领料审批/发料、库存调账、成品登记、出库；不能审采购单、不能做质检
        List<String> storekeeper = matrix.get("storekeeper");
        assertTrue(storekeeper.contains("purchase:inbound:create"));
        assertTrue(storekeeper.contains("purchase:inbound:store"));
        assertTrue(storekeeper.contains("inventory:pick:approve"));
        assertTrue(storekeeper.contains("inventory:pick:execute"));
        assertTrue(storekeeper.contains("inventory:stock:adjust"));
        assertTrue(storekeeper.contains("outbound:manage:confirm"));
        assertFalse(storekeeper.contains("purchase:order:create"));
        assertFalse(storekeeper.contains("purchase:order:approve"));
        assertFalse(storekeeper.contains("purchase:inbound:qc"));
        assertFalse(storekeeper.contains("outbound:product:qc"));

        // 3. 质检员：只负责来料质检与成品质检；不能采购、不能入库建单/上架、不能领料、不能出库
        List<String> qc = matrix.get("qc_inspector");
        assertTrue(qc.contains("purchase:inbound:qc"));
        assertTrue(qc.contains("outbound:product:qc"));
        assertFalse(qc.contains("purchase:order:create"));
        assertFalse(qc.contains("purchase:inbound:create"));
        assertFalse(qc.contains("purchase:inbound:store"));
        assertFalse(qc.contains("inventory:pick:apply"));
        assertFalse(qc.contains("outbound:manage:create"));

        // 4. 普通员工（含财务）：可提领料申请 + 全链路只读；零审批/质检/上架/发料/出库/调账权
        List<String> employee = matrix.get("employee");
        assertTrue(employee.contains("inventory:pick:apply"));
        assertTrue(employee.contains("purchase:order:list"));
        assertTrue(employee.contains("outbound:manage:list"));
        assertFalse(employee.contains("inventory:pick:approve"));
        assertFalse(employee.contains("inventory:pick:execute"));
        assertFalse(employee.contains("inventory:stock:adjust"));
        assertFalse(employee.contains("purchase:order:create"));
        assertFalse(employee.contains("outbound:manage:create"));
    }

    @Test
    void testControllerLifecyclePermissionAnnotations() throws Exception {
        // 入库：建单提交 vs 质检 vs 上架分离
        assertPermission(InboundController.class, "submitQc", "purchase:inbound:create");
        assertPermission(InboundController.class, "executeQc", "purchase:inbound:qc");
        assertPermission(InboundController.class, "store", "purchase:inbound:store");
        assertPermission(InboundController.class, "directStore", "purchase:inbound:store");

        // 领料：申请 vs 审批 vs 执行发料分离
        assertPermission(PickController.class, "createApplication", "inventory:pick:apply");
        assertPermission(PickController.class, "approveApplication", "inventory:pick:approve");
        assertPermission(PickController.class, "createPickDocument", "inventory:pick:execute");
        assertPermission(PickController.class, "executePick", "inventory:pick:execute");
        assertPermission(PickController.class, "completePick", "inventory:pick:execute");

        // 库存：查询 vs 手工调整分离
        assertPermission(InventoryController.class, "list", "inventory:stock:query");
        assertPermission(InventoryController.class, "listWarningConfigs", "inventory:stock:query");
        assertPermission(InventoryController.class, "saveWarningConfig", "inventory:stock:adjust");
        assertPermission(InventoryController.class, "updateWarningConfig", "inventory:stock:adjust");
        assertPermission(InventoryController.class, "adjustStock", "inventory:stock:adjust");

        // 成品：登记 vs 质检分离
        assertPermission(ProductController.class, "create", "outbound:product:create");
        assertPermission(ProductController.class, "qc", "outbound:product:qc");

        // 出库：建单 vs 确认出库分离
        assertPermission(OutboundController.class, "create", "outbound:manage:create");
        assertPermission(OutboundController.class, "confirm", "outbound:manage:confirm");

        // 采购：分页查询修复为 purchase:order:list，生成入库单归属 purchase:inbound:create
        assertPermission(PurchaseOrderController.class, "page", "purchase:order:list");
        assertPermission(PurchaseOrderController.class, "generateInbound", "purchase:inbound:create");
    }

    private void assertPermission(Class<?> controllerClass, String methodName, String expectedPerm) {
        Method target = null;
        for (Method m : controllerClass.getDeclaredMethods()) {
            if (m.getName().equals(methodName)) {
                target = m;
                break;
            }
        }
        assertNotNull(target, "未找到方法: " + controllerClass.getSimpleName() + "." + methodName);
        RequiresPermissions rp = target.getAnnotation(RequiresPermissions.class);
        assertNotNull(rp, "方法缺少 @RequiresPermissions: " + controllerClass.getSimpleName() + "." + methodName);
        assertEquals(expectedPerm, rp.value()[0]);
    }
}
