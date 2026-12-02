package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class ProductResponse {

    private Long productId;

    private Long materialId;

    private String materialCode;

    private String materialName;

    private String serialNo;

    private String threadSpec;

    private BigDecimal rangeMin;

    private BigDecimal rangeMax;

    private BigDecimal accuracyClass;

    private String productionBatchNo;

    private LocalDate productionDate;

    private String qcResult;

    private String qcResultDesc;

    private LocalDateTime qcDate;

    private Long qcStaffId;

    private String qcStaffName;

    private String status;

    private String statusDesc;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}