package com.wms.service;

import com.wms.dto.CountActualRequest;
import com.wms.entity.CountDetail;
import com.wms.entity.InventoryCount;

import java.util.List;
import java.util.Map;

public interface CountService {

    Long createCount(InventoryCount count, List<CountDetail> details);

    void updateCount(InventoryCount count, List<CountDetail> details);

    void deleteCount(Long countId);

    InventoryCount getCountDetail(Long countId);

    List<InventoryCount> listPage(Integer pageNum, Integer pageSize, String countNo,
                                   String status, String countType, Long storageId);

    int count(String countNo, String status, String countType, Long storageId);

    void cancelCount(Long countId, String reason);

    void startCount(Long countId);

    void inputActualQuantities(Long countId, List<CountActualRequest> actualList);

    void reviewCount(Long countId, String reviewStatus, String diffReason);

    void completeCount(Long countId);

    int countByStorageId(Long storageId);

    Map<String, Long> countByStatus();
}