package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class MaterialResponse {

    private Long materialId;

    private String materialCode;

    private String materialName;

    private String category;

    private String specification;

    private String unit;

    private BigDecimal unitPrice;

    private BigDecimal minStock;

    private BigDecimal maxStock;

    private Integer leadTime;

    private Long supplierId;

    private Long managerId;

    private String managerName;

    private Integer isBatchManaged;

    private Integer status;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}