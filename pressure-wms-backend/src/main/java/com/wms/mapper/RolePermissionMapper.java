package com.wms.mapper;

import com.wms.entity.RolePermission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface RolePermissionMapper {
    int insert(RolePermission rolePerm);
    int deleteById(@Param("id") Long id);
    int deleteByRoleId(@Param("roleId") Long roleId);
    int deleteByPermId(@Param("permId") Long permId);
    int deleteBatch(@Param("ids") List<Long> ids);
    RolePermission selectById(@Param("id") Long id);
    List<RolePermission> selectByRoleId(@Param("roleId") Long roleId);
    List<RolePermission> selectByPermId(@Param("permId") Long permId);
    List<RolePermission> selectAll();
}