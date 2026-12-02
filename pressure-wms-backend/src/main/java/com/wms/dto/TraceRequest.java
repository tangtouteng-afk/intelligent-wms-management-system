package com.wms.dto;

import lombok.Data;

/**
 * 追溯创建/更新与分页查询请求 DTO
 */
@Data
public class TraceRequest {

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
     * 成品批次号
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
     * 入库单编号
     */
    private String inboundDocNo;

    /**
     * 领料单编号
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
     * 出库单编号
     */
    private String outboundDocNo;

    /**
     * 客户名称
     */
    private String customerName;

    /**
     * 其他追溯扩展数据（JSON）
     */
    private String traceData;

    /**
     * 页码（兼容 pageNum 与 page）
     */
    private Integer pageNum = 1;

    private Integer page;

    /**
     * 每页大小（兼容 pageSize 与 size）
     */
    private Integer pageSize = 10;

    private Integer size;

    public int resolvePageNum() {
        if (page != null && page > 0) {
            return page;
        }
        return pageNum != null && pageNum > 0 ? pageNum : 1;
    }

    public int resolvePageSize() {
        if (size != null && size > 0) {
            return size;
        }
        return pageSize != null && pageSize > 0 ? pageSize : 10;
    }
}
