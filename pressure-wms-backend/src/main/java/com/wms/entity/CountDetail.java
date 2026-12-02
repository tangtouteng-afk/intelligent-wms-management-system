package com.wms.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class CountDetail {

    private Long detailId;

    private Long countId;

    private Long materialId;

    private Long locationId;

    private String batchNo;

    private BigDecimal systemQuantity;

    private BigDecimal actualQuantity;

    private BigDecimal diffQuantity;

    private String diffReason;

    private String reviewStatus;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}