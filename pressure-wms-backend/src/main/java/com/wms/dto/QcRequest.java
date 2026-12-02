package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class QcRequest {

    private Long inboundDetailId;

    private String qcResult;

    private BigDecimal sampleQuantity;

    private BigDecimal defectQuantity;

    private String defectDescription;

    private String attachmentUrl;
}