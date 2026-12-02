package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 库房表 entity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class Warehouse extends BaseEntity {

    private Long warehouseId;

    private Long companyId;

    private String warehouseCode;

    private String warehouseName;

    private String address;

    private String manager;

    /** 0-停用，1-启用 */
    private Integer status;
}