package com.wms.mapper;

import com.wms.entity.UserRole;

import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface UserRoleMapper {
    int insert(UserRole userRole);
    int deleteById(@Param("id") Long id);
    int deleteByUserId(@Param("userId") Long userId);
    int deleteByRoleId(@Param("roleId") Long roleId);
    int deleteBatch(@Param("ids") List<Long> ids);
    UserRole selectById(@Param("id") Long id);
    List<UserRole> selectByUserId(@Param("userId") Long userId);
    List<UserRole> selectByRoleId(@Param("roleId") Long roleId);
    List<UserRole> selectAll();
}