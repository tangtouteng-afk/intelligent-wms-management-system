package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class InventoryTransactionResponse {

    private Long transactionId;

    private Long materialId;

    private String materialCode;

    private String materialName;

    private Long locationId;

    private String locationCode;

    private String batchNo;

    private String transactionType;

    private String transactionTypeDesc;

    private BigDecimal quantity;

    private BigDecimal beforeQuantity;

    private BigDecimal afterQuantity;

    private String referenceType;

    private Long referenceId;

    private Long operatorId;

    private String operatorName;

    private LocalDateTime transactionTime;

    private String remark;
}