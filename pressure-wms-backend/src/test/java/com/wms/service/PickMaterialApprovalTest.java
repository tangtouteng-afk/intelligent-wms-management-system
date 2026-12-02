package com.wms.service;

import com.wms.common.exception.BusinessException;
import com.wms.controller.PickController;
import com.wms.entity.Material;
import com.wms.entity.PickApplication;
import com.wms.entity.Role;
import com.wms.entity.User;
import com.wms.mapper.LocationMapper;
import com.wms.mapper.MaterialMapper;
import com.wms.mapper.PickApplicationMapper;
import com.wms.mapper.PickDetailMapper;
import com.wms.mapper.PickDocumentMapper;
import com.wms.mapper.RoleMapper;
import com.wms.mapper.StorageMapper;
import com.wms.mapper.UserMapper;
import com.wms.service.impl.PickServiceImpl;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class PickMaterialApprovalTest {

    @Test
    void createApplicationAutoBindsWarehouseAdminFromSelectedMaterial() {
        PickApplicationMapper appMapper = mock(PickApplicationMapper.class);
        PickDetailMapper detailMapper = mock(PickDetailMapper.class);
        PickDocumentMapper docMapper = mock(PickDocumentMapper.class);
        InventoryService inventoryService = mock(InventoryService.class);
        MaterialMapper materialMapper = mock(MaterialMapper.class);
        LocationMapper locationMapper = mock(LocationMapper.class);
        StorageMapper storageMapper = mock(StorageMapper.class);
        UserMapper userMapper = mock(UserMapper.class);
        RoleMapper roleMapper = mock(RoleMapper.class);

        Material mat = new Material();
        mat.setMaterialId(5L);
        mat.setMaterialCode("M_D005");
        mat.setMaterialName("指针组件");
        mat.setManagerId(7L);
        mat.setStatus(1);
        when(materialMapper.selectByIds(anyCollection())).thenReturn(Collections.singletonList(mat));

        User manager = new User();
        manager.setUserId(7L);
        manager.setRealName("孙伟");
        manager.setStatus(1);
        when(userMapper.selectById(7L)).thenReturn(manager);
        when(appMapper.insert(any())).thenReturn(1);

        BasicDataCacheService cache = new BasicDataCacheService(materialMapper, locationMapper, storageMapper);
        PickServiceImpl service = new PickServiceImpl(
                appMapper, detailMapper, docMapper, inventoryService,
                cache, materialMapper, userMapper, roleMapper
        );

        PickApplication app = new PickApplication();
        app.setApplicationNo("PA-20261128-001");
        app.setMaterialId(5L);
        app.setApproverId(999L); // 模拟前端篡改审批人，应被服务端强制覆盖为物料分管人 7L
        app.setApplicantId(3L);
        app.setDeptId(3L);
        app.setExpectedPickDate(LocalDate.now());

        service.createApplication(app);

        assertEquals(7L, app.getApproverId());
        assertEquals("指针组件", app.getWorkOrderNo());
    }

    @Test
    void approvalEnforcesAssignedWarehouseAdminSoDAndSuperAdminEmergencyOverride() {
        PickApplicationMapper appMapper = mock(PickApplicationMapper.class);
        PickDetailMapper detailMapper = mock(PickDetailMapper.class);
        PickDocumentMapper docMapper = mock(PickDocumentMapper.class);
        InventoryService inventoryService = mock(InventoryService.class);
        RoleMapper roleMapper = mock(RoleMapper.class);

        Role whAdminRole = new Role();
        whAdminRole.setRoleCode("warehouse_admin");
        Role superAdminRole = new Role();
        superAdminRole.setRoleCode("admin");
        Role storekeeperRole = new Role();
        storekeeperRole.setRoleCode("storekeeper");

        when(roleMapper.selectByUserId(3L)).thenReturn(Collections.singletonList(storekeeperRole));
        when(roleMapper.selectByUserId(7L)).thenReturn(Collections.singletonList(whAdminRole));  // 孙伟（分管人）
        when(roleMapper.selectByUserId(12L)).thenReturn(Collections.singletonList(whAdminRole)); // 另一名仓库管理员
        when(roleMapper.selectByUserId(1L)).thenReturn(Collections.singletonList(superAdminRole)); // 超级管理员

        PickServiceImpl service = new PickServiceImpl(
                appMapper, detailMapper, docMapper, inventoryService,
                null, null, null, roleMapper
        );

        PickApplication submitted = new PickApplication();
        submitted.setApplicationId(20L);
        submitted.setApplicantId(3L);
        submitted.setApproverId(7L);
        submitted.setStatus("SUBMITTED");
        submitted.setRemark("产线急用");
        when(appMapper.selectById(20L)).thenReturn(submitted);
        when(appMapper.updateApprovalStatusCas(eq(20L), eq("SUBMITTED"), eq("APPROVED"), anyLong(), any(), any()))
                .thenReturn(1);

        // 1. 普通仓管员无权审批
        assertThrows(BusinessException.class, () -> service.approveApplicationAs(20L, 3L));

        // 2. 非本物料分管的另一名仓库管理员（userId=12）无权审批
        BusinessException wrongManagerEx = assertThrows(BusinessException.class,
                () -> service.approveApplicationAs(20L, 12L));
        assertTrue(wrongManagerEx.getMessage().contains("无权审批"));

        // 3. 职责分离：若分管人自己提的单（applicantId == 7L），禁止自提自批
        submitted.setApplicantId(7L);
        BusinessException sodEx = assertThrows(BusinessException.class,
                () -> service.approveApplicationAs(20L, 7L));
        assertTrue(sodEx.getMessage().contains("职责分离"));
        submitted.setApplicantId(3L);

        // 4. 对应分管仓库管理员（userId=7）正常审批通过
        service.approveApplicationAs(20L, 7L);
        verify(appMapper).updateApprovalStatusCas(eq(20L), eq("SUBMITTED"), eq("APPROVED"), eq(7L), any(), eq("产线急用"));

        // 5. 紧急情况：超级管理员（userId=1）可跨物料审批所有申请，并自动留痕【超管紧急审批】
        ArgumentCaptor<String> remarkCaptor = ArgumentCaptor.forClass(String.class);
        service.approveApplicationAs(20L, 1L);
        verify(appMapper).updateApprovalStatusCas(eq(20L), eq("SUBMITTED"), eq("APPROVED"), eq(1L), any(), remarkCaptor.capture());
        assertTrue(remarkCaptor.getValue().contains("【超管紧急审批】"));
    }

    @Test
    void pickControllerApproveAndRejectRequireApprovePermission() throws Exception {
        Method approve = PickController.class.getMethod("approveApplication", Long.class);
        Method reject = PickController.class.getMethod("rejectApplication", Long.class, String.class);

        RequiresPermissions approvePerm = approve.getAnnotation(RequiresPermissions.class);
        RequiresPermissions rejectPerm = reject.getAnnotation(RequiresPermissions.class);

        assertNotNull(approvePerm);
        assertNotNull(rejectPerm);
        assertArrayEquals(new String[]{"inventory:pick:approve"}, approvePerm.value());
        assertArrayEquals(new String[]{"inventory:pick:approve"}, rejectPerm.value());
    }
}
