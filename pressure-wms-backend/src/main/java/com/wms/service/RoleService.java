package com.wms.service;

import com.wms.common.PageResult;
import com.wms.entity.Role;
import com.wms.entity.RolePermission;

import java.util.List;

public interface RoleService {

    Role create(Role role);
    Role getById(Long id);
    Role getByCode(String roleCode);
    PageResult<Role> page(Integer pageNum, Integer pageSize, String keyword);
    boolean update(Role role);
    boolean delete(Long id);
    boolean deleteBatch(List<Long> ids);
    List<Role> selectAll();

    // ---------- 角色-权限分配 ----------
    /**
     * 为角色分配权限
     */
    void assignPermissions(Long roleId, List<Long> permIds);

    /**
     * 获取角色的权限ID列表
     */
    List<Long> getRolePermissionIds(Long roleId);
}