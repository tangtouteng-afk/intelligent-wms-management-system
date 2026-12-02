package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.entity.Department;
import com.wms.mapper.DepartmentMapper;
import com.wms.service.DepartmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Log4j2
@Service
@RequiredArgsConstructor
public class DepartmentServiceImpl implements DepartmentService {

    private final DepartmentMapper departmentMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Department create(Department department) {
        log.info("创建部门，编码：{}", department.getDeptCode());
        if (departmentMapper.selectByCode(department.getDeptCode()) != null) {
            throw new BusinessException("部门编码已存在");
        }
        departmentMapper.insert(department);
        return department;
    }

    @Override
    public Department getById(Long id) {
        Department department = departmentMapper.selectById(id);
        if (department == null) {
            throw new BusinessException("部门不存在");
        }
        return department;
    }

    @Override
    public Department getByCode(String deptCode) {
        Department department = departmentMapper.selectByCode(deptCode);
        if (department == null) {
            throw new BusinessException("部门不存在");
        }
        return department;
    }

    @Override
    public List<Department> listByCompany(Long companyId) {
        return departmentMapper.selectByCompanyId(companyId);
    }

    @Override
    public PageResult<Department> page(Integer pageNum, Integer pageSize, String keyword, Long companyId) {
        int offset = (pageNum - 1) * pageSize;
        List<Department> list;
        Long total;
        if (companyId != null) {
            list = departmentMapper.selectByCompanyId(companyId);
            total = (long) list.size();
        } else {
            list = departmentMapper.selectPage(offset, pageSize, keyword);
            total = departmentMapper.count(keyword);
        }
        return PageResult.of(total, list, pageNum, pageSize);
    }

    @Override
    public List<Department> listAll() {
        return departmentMapper.selectAll();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean update(Department department) {
        if (department.getDeptId() == null) {
            throw new BusinessException("部门ID不能为空");
        }
        Department exist = departmentMapper.selectById(department.getDeptId());
        if (exist == null) {
            throw new BusinessException("部门不存在");
        }
        return departmentMapper.update(department) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean delete(Long id) {
        getById(id);
        return departmentMapper.deleteById(id) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的部门");
        }
        return departmentMapper.deleteBatch(ids) > 0;
    }
}