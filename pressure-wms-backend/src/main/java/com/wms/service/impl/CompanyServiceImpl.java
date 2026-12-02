package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.entity.Company;
import com.wms.entity.Department;
import com.wms.mapper.CompanyMapper;
import com.wms.mapper.DepartmentMapper;
import com.wms.service.CompanyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Log4j2
@Service
@RequiredArgsConstructor
public class CompanyServiceImpl implements CompanyService {

    private final CompanyMapper companyMapper;
    private final DepartmentMapper departmentMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Company create(Company company) {
        log.info("创建公司，编码：{}", company.getCompanyCode());
        if (companyMapper.selectByCode(company.getCompanyCode()) != null) {
            throw new BusinessException("公司编码已存在");
        }
        companyMapper.insert(company);
        return company;
    }

    @Override
    public Company getById(Long id) {
        Company company = companyMapper.selectById(id);
        if (company == null) {
            throw new BusinessException("公司不存在");
        }
        return company;
    }

    @Override
    public Company getByCode(String companyCode) {
        Company company = companyMapper.selectByCode(companyCode);
        if (company == null) {
            throw new BusinessException("公司不存在");
        }
        return company;
    }

    @Override
    public PageResult<Company> page(Integer pageNum, Integer pageSize, String keyword) {
        int offset = (pageNum - 1) * pageSize;
        List<Company> list = companyMapper.selectPage(offset, pageSize, keyword);
        Long total = companyMapper.count(keyword);
        return PageResult.of(total, list, pageNum, pageSize);
    }

    @Override
    public List<Company> listAll() {
        return companyMapper.selectAll();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean update(Company company) {
        if (company.getCompanyId() == null) {
            throw new BusinessException("公司ID不能为空");
        }
        Company exist = companyMapper.selectById(company.getCompanyId());
        if (exist == null) {
            throw new BusinessException("公司不存在");
        }
        return companyMapper.update(company) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean delete(Long id) {
        Company company = getById(id);
        List<Department> departments = departmentMapper.selectByCompanyId(id);
        if (!departments.isEmpty()) {
            throw new BusinessException("该公司下存在部门，请先删除部门");
        }
        return companyMapper.deleteById(id) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的公司");
        }
        return companyMapper.deleteBatch(ids) > 0;
    }
}