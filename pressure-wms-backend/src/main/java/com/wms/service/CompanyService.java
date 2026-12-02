package com.wms.service;

import com.wms.common.PageResult;
import com.wms.entity.Company;
import java.util.List;

public interface CompanyService {

    Company create(Company company);

    Company getById(Long id);

    Company getByCode(String companyCode);

    PageResult<Company> page(Integer pageNum, Integer pageSize, String keyword);

    List<Company> listAll();

    boolean update(Company company);

    boolean delete(Long id);

    boolean deleteBatch(List<Long> ids);
}