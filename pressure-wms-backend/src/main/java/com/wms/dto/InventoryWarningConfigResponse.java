package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class InventoryWarningConfigResponse {

    private Long configId;

    private Long materialId;

    private String materialCode;

    private String materialName;

    private BigDecimal minThreshold;

    private BigDecimal maxThreshold;

    private String warnType;

    private String warnTypeDesc;

    private String notifyRoles;

    private Integer isEnabled;

    private LocalDateTime updatedTime;
}