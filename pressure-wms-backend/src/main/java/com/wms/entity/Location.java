package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 库位表 entity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class Location extends BaseEntity {

    private Long locationId;

    private Long storageId;

    private String locationCode;

    private String locationName;

    /** 是否占用：0-空，1-占用 */
    private Integer isOccupied;

    /** 0-停用，1-启用 */
    private Integer status;
}