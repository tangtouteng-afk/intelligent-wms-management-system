package com.wms.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class PurchaseOrderDetail {

    private Long detailId;

    private Long poId;

    private Long materialId;

    private BigDecimal quantity;

    private BigDecimal receivedQuantity;

    private BigDecimal inboundQuantity;

    private BigDecimal unitPrice;

    private BigDecimal amount;

    private LocalDate expectedDeliveryDate;

    private String status;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}