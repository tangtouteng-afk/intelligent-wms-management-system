package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class InventoryWarningConfigRequest {

    private Long configId;

    private Long materialId;

    private BigDecimal minThreshold;

    private BigDecimal maxThreshold;

    private String warnType;

    private String notifyRoles;

    private Integer isEnabled;
}