package com.wms.entity;

import lombok.Data;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 批次关系表
 */
@Data
public class BatchRelationship implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 关系ID */
    private Long relationId;

    /** 父批次号（成品批次） */
    private String parentBatchNo;

    /** 子批次号（原料批次） */
    private String childBatchNo;

    /** 物料ID */
    private Long materialId;

    /** 关系类型：PRODUCTION/ASSEMBLY */
    private String relationType;

    /** 使用数量 */
    private BigDecimal quantity;

    /** 创建时间 */
    private LocalDateTime createdTime;
}