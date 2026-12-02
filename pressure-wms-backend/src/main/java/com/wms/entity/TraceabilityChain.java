package com.wms.entity;

import lombok.Data;
import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 追溯链记录表
 */
@Data
public class TraceabilityChain implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 追溯记录ID */
    private Long traceId;

    /** 成品ID */
    private Long productId;

    /** 追溯编号 */
    private String traceNo;

    /** 成品批次号 */
    private String batchNo;

    /** 原料批次号 */
    private String rawMaterialBatch;

    /** 供应商ID */
    private Long supplierId;

    /** 入库单编号 */
    private String inboundDocNo;

    /** 领料单编号 */
    private String pickDocNo;

    /** 生产工单号 */
    private String workOrderNo;

    /** 校验记录编号 */
    private String qcRecordNo;

    /** 出库单编号 */
    private String outboundDocNo;

    /** 客户名称 */
    private String customerName;

    /** 追溯数据（JSON） */
    private String traceData;

    /** 创建时间 */
    private LocalDateTime createdTime;
}