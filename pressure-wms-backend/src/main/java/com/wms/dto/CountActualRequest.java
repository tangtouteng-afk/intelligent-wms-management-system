package com.wms.dto;  // ← 必须是这个包名

import lombok.Data;
import java.math.BigDecimal;

@Data
public class CountActualRequest {
    private Long detailId;
    private BigDecimal actualQuantity;
    private String remark;
}