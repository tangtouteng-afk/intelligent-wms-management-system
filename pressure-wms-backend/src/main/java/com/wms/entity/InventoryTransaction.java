package com.wms.entity;

import lombok.Data;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 库存流水表
 */
@Data
public class InventoryTransaction implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 流水ID */
    private Long transactionId;

    /** 物料ID */
    private Long materialId;

    /** 库位ID */
    private Long locationId;

    /** 批次号 */
    private String batchNo;

    /** 流水类型：IN/OUT/ADJUST/LOCK/UNLOCK */
    private String transactionType;

    /** 变动数量（正增负减） */
    private BigDecimal quantity;

    /** 变动前库存 */
    private BigDecimal beforeQuantity;

    /** 变动后库存 */
    private BigDecimal afterQuantity;

    /** 关联单据类型：INBOUND/OUTBOUND/PICK/ADJUST */
    private String referenceType;

    /** 关联单据ID */
    private Long referenceId;

    /** 操作人ID */
    private Long operatorId;

    /** 操作时间 */
    private LocalDateTime transactionTime;

    /** 备注 */
    private String remark;
}