package com.wms.service;

import com.wms.common.PageResult;
import com.wms.dto.SupplierRequest;
import com.wms.dto.SupplierResponse;

import java.util.List;

public interface SupplierService {

    SupplierResponse create(SupplierRequest request);

    SupplierResponse getById(Long id);

    SupplierResponse getByCode(String supplierCode);

    PageResult<SupplierResponse> page(Integer pageNum, Integer pageSize, String keyword);

    List<SupplierResponse> listAll();

    boolean update(SupplierRequest request);

    boolean delete(Long id);

    boolean deleteBatch(List<Long> ids);
}