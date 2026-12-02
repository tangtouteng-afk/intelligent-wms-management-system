package com.wms.service;

import com.wms.common.PageResult;
import com.wms.dto.OutboundRequest;
import com.wms.dto.OutboundResponse;

import java.util.List;

public interface OutboundService {

    OutboundResponse create(OutboundRequest request);

    OutboundResponse getById(Long id);

    PageResult<OutboundResponse> page(Integer pageNum, Integer pageSize, String keyword, String outboundType);

    boolean confirm(Long id);

    boolean cancel(Long id);

    boolean delete(Long id);

    boolean deleteBatch(List<Long> ids);

    boolean update(OutboundRequest request);

    boolean updateStatus(Long id, String status);

    boolean updateSyncStatus(Long id, String syncStatus);
}