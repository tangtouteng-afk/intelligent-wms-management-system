package com.wms.service;

import com.wms.common.PageResult;
import com.wms.dto.InventoryQueryRequest;
import com.wms.dto.InventoryResponse;
import com.wms.dto.InventoryWarning;
import com.wms.dto.InventoryTransactionResponse;
import com.wms.dto.InventoryWarningConfigRequest;
import com.wms.dto.InventoryWarningConfigResponse;

import java.math.BigDecimal;
import java.util.List;

/**
 * 库存管理 Service 接口
 */
public interface InventoryService {

    /**
     * 分页查询库存列表
     */
    PageResult<InventoryResponse> list(InventoryQueryRequest request, int page, int size);

    /**
     * 根据ID查询库存
     */
    InventoryResponse getById(Long id);

    /**
     * 入库操作
     */
    void inbound(Long materialId, Long locationId, String batchNo, BigDecimal quantity,
                 String referenceType, Long referenceId, Long operatorId);

    /**
     * 出库操作
     */
    void outbound(Long materialId, Long locationId, String batchNo, BigDecimal quantity,
                  String referenceType, Long referenceId, Long operatorId);

    /**
     * 锁定库存
     */
    void lockStock(Long materialId, Long locationId, String batchNo, BigDecimal quantity,
                   Long operatorId, String referenceType, Long referenceId);

    /**
     * 解锁库存
     */
    void unlockStock(Long materialId, Long locationId, String batchNo, BigDecimal quantity,
                     Long operatorId, String referenceType, Long referenceId);

    /**
     * 消费已锁定库存并按实发数量扣减（领料完结闭环）
     */
    void consumeLockedStock(Long materialId, Long locationId, String batchNo,
                            BigDecimal plannedQuantity, BigDecimal actualQuantity,
                            Long operatorId, String referenceType, Long referenceId);

    /**
     * 按唯一键（物料+库位+批次）安全增减库存（盘点调整等场景）
     */
    void adjustStockByUniqueKey(Long materialId, Long locationId, String batchNo,
                                BigDecimal delta, String referenceType, Long referenceId,
                                Long operatorId, String remark);

    /**
     * 库存调整
     */
    void adjustStock(Long id, BigDecimal quantity, String remark, Long operatorId, Long referenceId);

    /**
     * 分页查询库存流水
     */
    PageResult<InventoryTransactionResponse> listTransactions(InventoryQueryRequest request, int page, int size);

    /**
     * 查询预警配置列表
     */
    List<InventoryWarningConfigResponse> listWarningConfigs();

    /**
     * 保存预警配置
     */
    void saveWarningConfig(InventoryWarningConfigRequest request);

    /**
     * 更新预警配置
     */
    void updateWarningConfig(InventoryWarningConfigRequest request);

    /**
     * 检查库存预警
     */
    List<InventoryResponse> checkWarnings();

    // InventoryService.java
    List<InventoryWarning> getInventoryWarnings();
}