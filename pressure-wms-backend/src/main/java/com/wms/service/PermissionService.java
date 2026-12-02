package com.wms.service;

import com.wms.common.PageResult;
import com.wms.entity.Permission;

import java.util.List;

public interface PermissionService {

    Permission create(Permission permission);
    Permission getById(Long id);
    Permission getByCode(String permCode);
    PageResult<Permission> page(Integer pageNum, Integer pageSize, String keyword);
    boolean update(Permission permission);
    boolean delete(Long id);
    boolean deleteBatch(List<Long> ids);
    List<Permission> selectAll();
    List<Permission> selectByParentId(Long parentPermId);
}