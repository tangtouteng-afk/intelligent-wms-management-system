package com.wms.entity;

import lombok.Data;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 领料单明细表
 */
@Data
public class PickDetail implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 明细ID */
    private Long detailId;

    private java.util.List<ReturnEntry> returns = new java.util.ArrayList<>();

    @Data
    public static class ReturnEntry implements Serializable {
        private Long detailId;
        private BigDecimal quantity;
        private Long operatorId;
        private String reason;
        private LocalDateTime createdTime;
    }

    /** 领料单ID */
    private Long pickId;

    /** 物料ID */
    private Long materialId;

    /** 出库库位ID */
    private Long locationId;

    /** 批次号 */
    private String batchNo;

    /** 计划领料数量 */
    private BigDecimal plannedQuantity;

    /** 实际领料数量 */
    private BigDecimal actualQuantity;

    /** 已退料数量 */
    private BigDecimal returnedQuantity;

    /** 校验状态：PENDING/PASS/FAIL */
    private String checkStatus;

    /** 校验备注 */
    private String checkRemark;

    /** 创建时间 */
    private LocalDateTime createdTime;

    /** 更新时间 */
    private LocalDateTime updatedTime;
}