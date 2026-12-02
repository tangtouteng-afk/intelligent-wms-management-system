package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 出库单实体类
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OutboundDocument extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 出库单ID
     */
    private Long outboundId;

    /**
     * 出库单编号
     */
    private String outboundNo;

    /**
     * 出库类型：
     * SALE：销售出库
     * PICK：领料出库
     * RETURN：退货出库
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
     * 出库状态：
     * DRAFT：草稿
     * OUTBOUND：已出库
     * COMPLETED：已完成
     */
    private String status;

    /**
     * ERP同步状态：
     * PENDING：待同步
     * SYNCED：同步成功
     * FAILED：同步失败
     */
    private String syncStatus;

    /**
     * 备注
     */
    private String remark;

    /**
     * 出库明细
     *
     * 该字段不属于outbound_document数据库表，
     * 用于接收前端传递的出库明细数据。
     */
    private List<OutboundDetail> details;
}