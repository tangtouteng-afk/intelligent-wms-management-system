package com.wms.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 追溯响应 DTO
 */
@Data
public class TraceResponse {

    /**
     * 追溯ID
     */
    private Long traceId;

    /**
     * 追溯编号
     */
    private String traceNo;

    /**
     * 成品ID
     */
    private Long productId;

    /**
     * 成品序列号
     */
    private String serialNo;

    /**
     * 成品名称
     */
    private String productName;

    /**
     * 批次号
     */
    private String batchNo;

    /**
     * 原料批次号
     */
    private String rawMaterialBatch;

    /**
     * 供应商ID
     */
    private Long supplierId;

    /**
     * 供应商名称
     */
    private String supplierName;

    /**
     * 入库单号
     */
    private String inboundDocNo;

    /**
     * 领料单号
     */
    private String pickDocNo;

    /**
     * 生产工单号
     */
    private String workOrderNo;

    /**
     * 质检记录编号
     */
    private String qcRecordNo;

    /**
     * 出库单号
     */
    private String outboundDocNo;

    /**
     * 客户名称
     */
    private String customerName;

    /**
     * 追溯数据（JSON）
     */
    private String traceData;

    /**
     * 创建时间
     */
    private LocalDateTime createdTime;

    /**
     * 子批次列表（正向追溯）
     */
    private List<BatchRelationResponse> childBatches;

    /**
     * 父批次列表（反向追溯）
     */
    private List<BatchRelationResponse> parentBatches;

    /**
     * 批次关系 DTO
     */
    @Data
    public static class BatchRelationResponse {
        private Long relationId;
        private String parentBatchNo;
        private String childBatchNo;
        private Long materialId;
        private String materialName;
        private String materialCode;
        private String relationType;
        private String relationTypeDesc;
        private Double quantity;
        private LocalDateTime createdTime;
    }
}