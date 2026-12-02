package com.wms.service;

import com.wms.common.PageResult;
import com.wms.dto.MaterialRequest;
import com.wms.dto.MaterialResponse;

import java.util.List;

public interface MaterialService {

    MaterialResponse create(MaterialRequest request);

    MaterialResponse getById(Long id);

    PageResult<MaterialResponse> page(Integer pageNum, Integer pageSize, String keyword, String category);

    List<MaterialResponse> listAll();

    boolean update(MaterialRequest request);

    boolean updateStatus(Long id, Integer status);

    boolean delete(Long id);

    boolean deleteBatch(List<Long> ids);
}