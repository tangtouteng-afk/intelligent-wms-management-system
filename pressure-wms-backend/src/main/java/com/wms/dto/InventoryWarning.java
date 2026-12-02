package com.wms.dto;

import lombok.Data;
import java.math.BigDecimal;

@Data
public class InventoryWarning {
    private Long materialId;
    private String materialCode;
    private String materialName;
    private String specification;
    private String unit;
    private BigDecimal currentStock;      // 当前库存
    private BigDecimal minThreshold;      // 最低阈值
    private BigDecimal maxThreshold;      // 最高阈值
    private String warningLevel;          // 预警等级：LOW / HIGH / NORMAL
    private String warningMessage;        // 预警描述信息
}