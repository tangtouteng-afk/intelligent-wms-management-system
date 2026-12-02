package com.wms.entity;

import lombok.Data;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 实时库存表
 */
@Data
public class Inventory implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 库存记录ID */
    private Long inventoryId;

    /** 物料ID */
    private Long materialId;

    /** 库位ID */
    private Long locationId;

    /** 批次号 */
    private String batchNo;

    /** 当前库存数量 */
    private BigDecimal quantity;

    /** 锁定数量 */
    private BigDecimal lockedQuantity;

    /** 最后入库时间 */
    private LocalDateTime lastInboundTime;

    /** 最后出库时间 */
    private LocalDateTime lastOutboundTime;

    /** 更新时间 */
    private LocalDateTime updatedTime;
}