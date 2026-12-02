package com.wms.mapper;

import com.wms.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.Collection;
import java.util.List;

@Mapper
public interface UserMapper {

    int insert(User user);
    User selectByUsername(@Param("username") String username);
    User selectByEmployeeNo(@Param("employeeNo") String employeeNo);

    User selectById(@Param("id") Long id);

    @org.apache.ibatis.annotations.Select("SELECT status FROM user WHERE user_id = #{id}")
    Integer selectAccountStatus(@Param("id") Long id);

    List<User> selectByIds(@Param("ids") Collection<Long> ids);

    List<User> selectActiveByRoleCode(@Param("roleCode") String roleCode);

    List<User> selectAll();

    List<User> selectPage(@Param("offset") Integer offset,
                          @Param("limit") Integer limit,
                          @Param("keyword") String keyword);

    Long count(@Param("keyword") String keyword);

    int update(User user);

    int updateStatus(@Param("id") Long id, @Param("status") Integer status);

    int deleteById(@Param("id") Long id);

    int deleteBatch(@Param("ids") List<Long> ids);

    int updateLastLoginTime(@Param("id") Long id);

    int updatePasswordById(@Param("userId") Long userId, @Param("password") String password);
}
