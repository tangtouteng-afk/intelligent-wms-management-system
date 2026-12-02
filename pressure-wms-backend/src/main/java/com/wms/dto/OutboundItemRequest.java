package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class OutboundItemRequest {

    private Long materialId;

    private BigDecimal quantity;

    private String batchNo;

    private Long locationId;

    /** 成品出库时指定的成品ID列表（与数量一致） */
    private List<Long> productIds;
}