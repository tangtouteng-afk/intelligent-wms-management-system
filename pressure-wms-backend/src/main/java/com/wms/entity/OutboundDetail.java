package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 出库单明细实体类
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class OutboundDetail extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 明细ID
     */
    private Long detailId;

    /**
     * 出库单ID
     */
    private Long outboundId;

    /**
     * 物料ID
     */
    private Long materialId;

    /**
     * 出库库位ID
     */
    private Long locationId;

    /**
     * 批次号
     */
    private String batchNo;

    /**
     * 出库数量
     */
    private BigDecimal quantity;

    /**
     * 出库单价
     */
    private BigDecimal unitPrice;

    /**
     * 小计金额
     */
    private BigDecimal totalAmount;
}