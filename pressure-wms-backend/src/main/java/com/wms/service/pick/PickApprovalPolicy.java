package com.wms.service.pick;

import lombok.RequiredArgsConstructor;

import com.wms.common.exception.BusinessException;
import com.wms.entity.Material;
import com.wms.entity.PickApplication;
import com.wms.entity.Role;
import com.wms.entity.User;
import com.wms.mapper.MaterialMapper;
import com.wms.mapper.RoleMapper;
import com.wms.mapper.UserMapper;
import com.wms.service.BasicDataCacheService;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 物料分管人绑定与审批权限规则，由领料事务入口调用。 */
@RequiredArgsConstructor
public final class PickApprovalPolicy {
    private final BasicDataCacheService basicDataCacheService;
    private final MaterialMapper materialMapper;
    private final UserMapper userMapper;
    private final RoleMapper roleMapper;

    public void bindMaterialAndApprover(PickApplication application) {
        Material material = null;
        if (application.getMaterialId() != null) {
            material = loadMaterialById(application.getMaterialId());
            if (material == null || (material.getStatus() != null && material.getStatus() == 0)) {
                throw new IllegalArgumentException("所选领用物料不存在或已停用");
            }
            application.setWorkOrderNo(material.getMaterialName());
            if (material.getManagerId() == null) {
                throw new IllegalArgumentException("物料【" + material.getMaterialName() + "】尚未配置分管仓库管理员，请联系管理员分配");
            }
            if (userMapper != null) {
                User manager = userMapper.selectById(material.getManagerId());
                if (manager == null || manager.getStatus() == null || manager.getStatus() != 1) {
                    throw new IllegalArgumentException("物料【" + material.getMaterialName() + "】绑定的分管仓库管理员账号不可用，请重新分配");
                }
            }
            // 服务端权威绑定该物料的分管仓库管理员，忽略前端传入的任意篡改值
            application.setApproverId(material.getManagerId());
            return;
        }

        // 兼容未传 materialId 但传了物料名称（workOrderNo）的场景
        if (application.getWorkOrderNo() != null && !application.getWorkOrderNo().trim().isEmpty() && materialMapper != null) {
            String targetName = application.getWorkOrderNo().trim();
            List<Material> all = materialMapper.selectAll();
            if (all != null) {
                for (Material m : all) {
                    if (m != null && targetName.equals(m.getMaterialName())) {
                        application.setMaterialId(m.getMaterialId());
                        application.setApproverId(m.getManagerId());
                        break;
                    }
                }
            }
        }
    }

    public boolean checkAndDetermineEmergencyOverride(PickApplication application, Long operatorUserId) {
        if (operatorUserId == null || roleMapper == null) {
            return false;
        }

        List<Role> roles = roleMapper.selectByUserId(operatorUserId);
        Set<String> roleCodes = roles == null ? Collections.emptySet()
                : roles.stream().map(Role::getRoleCode).filter(Objects::nonNull).collect(Collectors.toSet());

        boolean isSuperAdmin = roleCodes.contains("admin");
        boolean isWarehouseAdmin = roleCodes.contains("storekeeper") || roleCodes.contains("warehouse_admin");

        if (!isSuperAdmin && !isWarehouseAdmin) {
            throw new BusinessException("无审批权限：仅分管仓库管理员或超级管理员可审批");
        }

        // 职责分离（SoD）：非超级管理员禁止自提自批
        if (!isSuperAdmin && operatorUserId.equals(application.getApplicantId())) {
            throw new BusinessException("职责分离限制：不能审批本人提交的领料申请，请交由其他分管管理员或超级管理员处理");
        }

        Long boundApproverId = application.getApproverId();
        if (boundApproverId != null) {
            if (operatorUserId.equals(boundApproverId)) {
                return false;
            }
            if (isSuperAdmin) {
                return true;
            }
            throw new BusinessException("无权审批：该物料由其他仓库管理员分管，仅对应分管管理员或超级管理员（紧急情况）可审批");
        }

        return isSuperAdmin && !isWarehouseAdmin;
    }

    private Material loadMaterialById(Long materialId) {
        if (basicDataCacheService != null) {
            return basicDataCacheService.getMaterial(materialId);
        }
        if (materialMapper != null) {
            return materialMapper.selectById(materialId);
        }
        return null;
    }
}
