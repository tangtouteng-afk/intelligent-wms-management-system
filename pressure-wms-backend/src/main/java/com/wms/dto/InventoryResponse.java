package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class InventoryResponse {

    private Long inventoryId;

    private Long materialId;

    private String materialCode;

    private String materialName;

    private String category;

    private String unit;

    private Long locationId;

    private String locationCode;

    private String locationName;

    private String batchNo;

    private BigDecimal quantity;

    private BigDecimal lockedQuantity;

    private BigDecimal availableQuantity;

    private LocalDateTime lastInboundTime;

    private LocalDateTime lastOutboundTime;

    private LocalDateTime updatedTime;
}