package com.wms.mapper;

import com.wms.entity.Permission;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface PermissionMapper {
    int insert(Permission permission);
    int update(Permission permission);
    int deleteById(@Param("id") Long id);
    int deleteBatch(@Param("ids") List<Long> ids);
    Permission selectById(@Param("id") Long id);
    Permission selectByCode(@Param("permCode") String permCode);
    List<Permission> selectByParentId(@Param("parentPermId") Long parentPermId);
    List<Permission> selectPage(@Param("offset") int offset, @Param("limit") int limit, @Param("keyword") String keyword);
    Long count(@Param("keyword") String keyword);
    List<Permission> selectAll();
    List<Permission> selectByUserId(@Param("userId") Long userId);
}