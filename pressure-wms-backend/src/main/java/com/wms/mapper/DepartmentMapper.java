package com.wms.mapper;

import com.wms.entity.Department;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface DepartmentMapper {
    int insert(Department dept);
    int update(Department dept);
    int deleteById(@Param("id") Long id);
    int deleteBatch(@Param("ids") List<Long> ids);
    Department selectById(@Param("id") Long id);
    Department selectByCode(@Param("deptCode") String deptCode);
    List<Department> selectByCompanyId(@Param("companyId") Long companyId);
    List<Department> selectPage(@Param("offset") int offset, @Param("limit") int limit, @Param("keyword") String keyword);
    Long count(@Param("keyword") String keyword);
    List<Department> selectAll();
}