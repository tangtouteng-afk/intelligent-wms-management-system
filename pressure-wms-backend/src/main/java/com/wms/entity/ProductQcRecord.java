package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 成品校验记录实体类
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ProductQcRecord extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 校验记录ID
     */
    private Long qcId;

    /**
     * 成品ID
     */
    private Long productId;

    /**
     * 关联成品入库单ID
     */
    private Long inboundId;

    /**
     * 校验单编号
     */
    private String qcNo;

    /**
     * 校验设备ID
     */
    private String equipmentId;

    /**
     * 检测压力值
     */
    private BigDecimal pressureValue;

    /**
     * 环境温度
     */
    private BigDecimal temperature;

    /**
     * 环境湿度
     */
    private BigDecimal humidity;

    /**
     * 误差值
     */
    private BigDecimal deviation;

    /**
     * 校验结果
     * PASS：通过
     * FAIL：不通过
     */
    private String qcResult;

    /**
     * 校验日期
     */
    private LocalDateTime qcDate;

    /**
     * 校验员ID
     */
    private Long qcStaffId;

    /**
     * 原始校验数据
     * JSON格式
     */
    private String rawData;
}