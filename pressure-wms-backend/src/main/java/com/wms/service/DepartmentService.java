package com.wms.service;

import com.wms.common.PageResult;
import com.wms.entity.Department;
import java.util.List;

public interface DepartmentService {

    Department create(Department department);

    Department getById(Long id);

    Department getByCode(String deptCode);

    List<Department> listByCompany(Long companyId);

    PageResult<Department> page(Integer pageNum, Integer pageSize, String keyword, Long companyId);

    List<Department> listAll();

    boolean update(Department department);

    boolean delete(Long id);

    boolean deleteBatch(List<Long> ids);
}