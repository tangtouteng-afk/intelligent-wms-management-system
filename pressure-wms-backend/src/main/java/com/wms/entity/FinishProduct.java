package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 成品实体类
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class FinishProduct extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 成品ID
     */
    private Long productId;

    private Long inboundDetailId;

    /**
     * 关联物料ID
     */
    private Long materialId;

    /**
     * 成品序列号
     */
    private String serialNo;

    /**
     * 螺纹规格
     * 例如：M20、G1/4、NPT
     */
    private String threadSpec;

    /**
     * 量程下限
     * 单位：MPa
     */
    private BigDecimal rangeMin;

    /**
     * 量程上限
     * 单位：MPa
     */
    private BigDecimal rangeMax;

    /**
     * 精度等级
     * 例如：1.6、2.5
     */
    private BigDecimal accuracyClass;

    /**
     * 生产批次号
     */
    private String productionBatchNo;

    /**
     * 生产日期
     */
    private LocalDate productionDate;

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
     * 成品状态
     * IN_STOCK：已入库
     * OUTBOUND：已出库
     * QC_FAIL：校验失败
     */
    private String status;
}
