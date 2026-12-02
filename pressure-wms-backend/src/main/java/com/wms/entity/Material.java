package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.math.BigDecimal;

/**
 * 物料表 entity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class Material extends BaseEntity {

    private Long materialId;

    private String materialCode;

    private String materialName;

    private String category;

    private String specification;

    private String unit;

    private BigDecimal unitPrice;

    private BigDecimal minStock;

    private BigDecimal maxStock;

    private Integer leadTime;

    private Long supplierId;

    /** 分管仓库管理员ID（user.user_id） */
    private Long managerId;


    /** 是否批次管理：1-是，0-否 */
    private Integer isBatchManaged;

    /** 0-停用，1-启用 */
    private Integer status;
}