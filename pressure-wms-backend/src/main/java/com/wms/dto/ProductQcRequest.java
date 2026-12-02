package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ProductQcRequest {

    private Long productId;

    private String equipmentId;

    private BigDecimal pressureValue;

    private BigDecimal temperature;

    private BigDecimal humidity;

    private BigDecimal deviation;

    private String qcResult;

    private Long qcStaffId;

    private String rawData;
}
