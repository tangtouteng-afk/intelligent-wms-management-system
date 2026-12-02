package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.config.MyShiroRealm;
import com.wms.entity.Role;
import com.wms.entity.RolePermission;
import com.wms.mapper.RoleMapper;
import com.wms.mapper.RolePermissionMapper;
import com.wms.mapper.UserRoleMapper;
import com.wms.service.RoleService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Log4j2
@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    private final RoleMapper roleMapper;
    private final RolePermissionMapper rolePermissionMapper;
    private final UserRoleMapper userRoleMapper;

    @Autowired(required = false)
    private MyShiroRealm shiroRealm;

    private void evictAllAuthzCache() {
        if (shiroRealm != null) {
            shiroRealm.evictAllAuthorizationCache();
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Role create(Role role) {
        log.info("创建角色：{}", role.getRoleName());
        if (roleMapper.selectByCode(role.getRoleCode()) != null) {
            throw new BusinessException("角色编码已存在");
        }
        roleMapper.insert(role);
        return role;
    }

    @Override
    public Role getById(Long id) {
        Role role = roleMapper.selectById(id);
        if (role == null) {
            throw new BusinessException("角色不存在");
        }
        return role;
    }

    @Override
    public Role getByCode(String roleCode) {
        return roleMapper.selectByCode(roleCode);
    }

    @Override
    public PageResult<Role> page(Integer pageNum, Integer pageSize, String keyword) {
        int offset = (pageNum - 1) * pageSize;
        List<Role> list = roleMapper.selectPage(offset, pageSize, keyword);
        Long total = roleMapper.count(keyword);
        return PageResult.of(total, list, pageNum, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean update(Role role) {
        log.info("更新角色，ID：{}", role.getRoleId());
        getById(role.getRoleId());
        return roleMapper.update(role) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean delete(Long id) {
        getById(id);
        // 删除角色-权限关联
        rolePermissionMapper.deleteByRoleId(id);
        // 删除用户-角色关联
        userRoleMapper.deleteByRoleId(id);
        boolean deleted = roleMapper.deleteById(id) > 0;
        if (deleted) {
            evictAllAuthzCache();
        }
        return deleted;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的角色");
        }
        for (Long id : ids) {
            rolePermissionMapper.deleteByRoleId(id);
            // 删除用户-角色关联
            userRoleMapper.deleteByRoleId(id);
        }
        boolean deleted = roleMapper.deleteBatch(ids) > 0;
        if (deleted) {
            evictAllAuthzCache();
        }
        return deleted;
    }

    @Override
    public List<Role> selectAll() {
        return roleMapper.selectAll();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void assignPermissions(Long roleId, List<Long> permIds) {
        log.info("为角色{}分配权限，权限ID列表：{}", roleId, permIds);
        // 先删除原有权限
        rolePermissionMapper.deleteByRoleId(roleId);
        // 再添加新权限
        if (permIds != null && !permIds.isEmpty()) {
            for (Long permId : permIds) {
                RolePermission rp = new RolePermission();
                rp.setRoleId(roleId);
                rp.setPermId(permId);
                rolePermissionMapper.insert(rp);
            }
        }
        evictAllAuthzCache();
    }

    @Override
    public List<Long> getRolePermissionIds(Long roleId) {
        List<RolePermission> list = rolePermissionMapper.selectByRoleId(roleId);
        if (list == null || list.isEmpty()) {
            return new ArrayList<>();
        }
        return list.stream()
                .map(RolePermission::getPermId)
                .collect(Collectors.toList());
    }
}