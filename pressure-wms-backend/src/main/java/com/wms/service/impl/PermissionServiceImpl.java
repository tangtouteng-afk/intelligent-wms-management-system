package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.entity.Permission;
import com.wms.mapper.PermissionMapper;
import com.wms.service.PermissionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Log4j2
@Service
@RequiredArgsConstructor
public class PermissionServiceImpl implements PermissionService {

    private final PermissionMapper permissionMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Permission create(Permission permission) {
        log.info("创建权限：{}", permission.getPermName());
        if (permissionMapper.selectByCode(permission.getPermCode()) != null) {
            throw new BusinessException("权限编码已存在");
        }
        permissionMapper.insert(permission);
        return permission;
    }

    @Override
    public Permission getById(Long id) {
        Permission permission = permissionMapper.selectById(id);
        if (permission == null) {
            throw new BusinessException("权限不存在");
        }
        return permission;
    }

    @Override
    public Permission getByCode(String permCode) {
        return permissionMapper.selectByCode(permCode);
    }

    @Override
    public PageResult<Permission> page(Integer pageNum, Integer pageSize, String keyword) {
        int offset = (pageNum - 1) * pageSize;
        List<Permission> list = permissionMapper.selectPage(offset, pageSize, keyword);
        Long total = permissionMapper.count(keyword);
        return PageResult.of(total, list, pageNum, pageSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean update(Permission permission) {
        log.info("更新权限，ID：{}", permission.getPermId());
        getById(permission.getPermId());
        return permissionMapper.update(permission) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean delete(Long id) {
        getById(id);
        return permissionMapper.deleteById(id) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的权限");
        }
        return permissionMapper.deleteBatch(ids) > 0;
    }

    @Override
    public List<Permission> selectAll() {
        return permissionMapper.selectAll();
    }

    @Override
    public List<Permission> selectByParentId(Long parentPermId) {
        return permissionMapper.selectByParentId(parentPermId);
    }
}