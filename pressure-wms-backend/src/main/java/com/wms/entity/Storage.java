package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 仓库表 entity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class Storage extends BaseEntity {

    private Long storageId;

    private Long warehouseId;

    private String storageCode;

    private String storageName;

    private String storageType;

    /** 0-停用，1-启用 */
    private Integer status;
}