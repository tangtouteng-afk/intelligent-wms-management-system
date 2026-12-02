package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class ProductRequest {

    private Long productId;

    private Long materialId;

    private String serialNo;

    private String threadSpec;

    private BigDecimal rangeMin;

    private BigDecimal rangeMax;

    private BigDecimal accuracyClass;

    private String productionBatchNo;

    private LocalDate productionDate;

    private String status;

    /**
     * 可选：关联生产领料单ID（创建成品时自动建立原料批次关系与初始追溯链）
     */
    private Long pickId;

    /**
     * 可选：关联生产工单号
     */
    private String workOrderNo;
}
