package com.wms.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class InboundDetail {

    private Long detailId;

    private Long inboundId;

    private Long poDetailId;

    private Long materialId;

    private Long locationId;

    private String batchNo;

    private BigDecimal quantity;

    private BigDecimal unitPrice;

    private BigDecimal totalAmount;

    private String qcResult;

    private java.util.List<String> serialNos;

    private LocalDateTime createdTime;
}
