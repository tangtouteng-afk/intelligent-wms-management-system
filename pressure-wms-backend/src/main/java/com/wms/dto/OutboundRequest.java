package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class OutboundRequest {

    /**
     * 出库单ID（更新时必填）
     */
    private Long outboundId;

    /**
     * 出库单号
     */
    private String outboundNo;

    /**
     * 出库类型
     */
    private String outboundType;

    /**
     * 关联领料单ID
     */
    private Long pickId;

    /**
     * 销售订单号
     */
    private String salesOrderNo;

    /**
     * 客户名称
     */
    private String customerName;

    /**
     * 出库仓库ID
     */
    private Long storageId;

    /**
     * 操作人ID
     */
    private Long operatorId;

    /**
     * 出库日期
     */
    private LocalDateTime outboundDate;

    /**
     * 出库总数量
     */
    private BigDecimal totalQuantity;

    /**
     * 状态
     */
    private String status;

    /**
     * 同步状态
     */
    private String syncStatus;

    /**
     * 备注
     */
    private String remark;

    /**
     * 出库明细
     */
    private List<OutboundItemRequest> details;
}