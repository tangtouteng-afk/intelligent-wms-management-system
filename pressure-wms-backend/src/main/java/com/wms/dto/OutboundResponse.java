package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class OutboundResponse {

    private Long outboundId;

    private String outboundNo;

    private String outboundType;

    private Long pickId;

    private String salesOrderNo;

    private String customerName;

    private Long storageId;

    private String storageName;

    private Long operatorId;

    private String operatorName;

    private LocalDateTime outboundDate;

    private BigDecimal totalQuantity;

    private String status;

    private String syncStatus;

    private String remark;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;

    private List<OutboundItemResponse> details;
}