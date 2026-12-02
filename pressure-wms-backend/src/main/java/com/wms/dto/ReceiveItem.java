package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ReceiveItem {
    private Long detailId;
    private BigDecimal receiveQuantity;
    private String remark;
}