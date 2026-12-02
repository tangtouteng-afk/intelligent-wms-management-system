package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 成品入库单实体类
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductInbound extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 入库单ID
     */
    private Long inboundId;

    /**
     * 入库单编号
     */
    private String inboundNo;

    /**
     * MES生产工单号
     */
    private String workOrderNo;

    /**
     * 入库仓库ID
     */
    private Long storageId;

    /**
     * 操作人ID
     */
    private Long operatorId;

    /**
     * 入库日期
     */
    private LocalDateTime inboundDate;

    /**
     * 入库总数量
     */
    private Integer totalQuantity;

    /**
     * 入库状态
     * DRAFT：草稿
     * COMPLETED：已完成
     */
    private String status;

    /**
     * MES同步状态
     * PENDING：待同步
     * SYNCED：同步成功
     * FAILED：同步失败
     */
    private String syncStatus;
}