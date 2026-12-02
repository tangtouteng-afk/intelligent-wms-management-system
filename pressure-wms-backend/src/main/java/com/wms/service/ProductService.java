package com.wms.service;

import com.wms.common.PageResult;
import com.wms.dto.*;
import com.wms.entity.ErpSyncLog;
import com.wms.entity.MesSyncLog;
import com.wms.entity.ProductQcRecord;

import java.util.List;

public interface ProductService {

    // ==================== 成品管理 ====================

    ProductResponse create(ProductRequest request);

    void update(ProductRequest request);

    void delete(Long id);

    ProductResponse getById(Long id);

    ProductResponse getBySerialNo(String serialNo);

    PageResult<ProductResponse> page(Integer pageNum, Integer pageSize, String serialNo, String status, String qcResult, Long materialId, String productionBatchNo);

    void changeStatus(Long id, String status);

    // ==================== 成品质检 ====================

    ProductResponse qc(ProductQcRequest request);

    List<ProductQcRecord> getQcRecords(Long productId);

    void deleteQcRecord(Long qcId);

    // ==================== ERP同步日志 ====================

    Long createErpLog(ErpSyncLogRequest request);

    void updateErpLogStatus(Long id, String syncStatus, String responseData, String errorMessage);

    PageResult<ErpSyncLog> pageErpLogs(Integer pageNum, Integer pageSize, String syncType, String syncDirection, String syncStatus, String referenceNo);

    // ==================== MES同步日志 ====================

    Long createMesLog(MesSyncLogRequest request);

    void updateMesLogStatus(Long id, String syncStatus, String responseData, String errorMessage);

    PageResult<MesSyncLog> pageMesLogs(Integer pageNum, Integer pageSize, String syncType, String syncDirection, String syncStatus, String referenceNo);
}