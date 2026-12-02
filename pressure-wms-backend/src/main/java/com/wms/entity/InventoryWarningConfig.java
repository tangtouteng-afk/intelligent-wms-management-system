package com.wms.entity;

import lombok.Data;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 库存预警配置表
 */
@Data
public class InventoryWarningConfig implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 配置ID */
    private Long configId;

    /** 物料ID */
    private Long materialId;

    /** 最低库存阈值 */
    private BigDecimal minThreshold;

    /** 最高库存阈值 */
    private BigDecimal maxThreshold;

    /** 预警类型：LOW/HIGH/BOTH */
    private String warnType;

    /** 通知角色列表（逗号分隔） */
    private String notifyRoles;

    /** 是否启用：0-禁用，1-启用 */
    private Integer isEnabled;

    /** 更新时间 */
    private LocalDateTime updatedTime;
}