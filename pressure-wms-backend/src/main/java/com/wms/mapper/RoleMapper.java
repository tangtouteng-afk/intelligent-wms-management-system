package com.wms.mapper;

import com.wms.entity.Role;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@Mapper
public interface RoleMapper {
    int insert(Role role);
    int update(Role role);
    int deleteById(@Param("id") Long id);
    int deleteBatch(@Param("ids") List<Long> ids);
    Role selectById(@Param("id") Long id);
    Role selectByCode(@Param("roleCode") String roleCode);
    List<Role> selectPage(@Param("offset") int offset, @Param("limit") int limit, @Param("keyword") String keyword);
    Long count(@Param("keyword") String keyword);
    List<Role> selectAll();
    List<Role> selectByUserId(@Param("userId") Long userId);
    List<Map<String, Object>> selectRolesByUserIds(@Param("userIds") Collection<Long> userIds);
}