package com.wms.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class QcRecord {

    private Long qcId;

    private Long inboundDetailId;

    private String qcNo;

    private String qcType;

    private Long qcStaffId;

    private BigDecimal sampleQuantity;

    private BigDecimal defectQuantity;

    private String defectDescription;

    private String qcResult;

    private LocalDateTime qcDate;

    private String attachmentUrl;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}