package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class OutboundItemResponse {

    private Long detailId;

    private Long outboundId;

    private Long materialId;

    private String materialName;

    private String materialCode;

    private Long locationId;

    private String locationCode;

    private String batchNo;

    private BigDecimal quantity;

    private BigDecimal unitPrice;

    private BigDecimal totalAmount;

    private LocalDateTime createdTime;

    private List<Long> productIds;

    private List<String> serialNos;
}