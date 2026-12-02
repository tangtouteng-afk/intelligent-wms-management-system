package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 物料扩展属性表 entity（EAV模式）
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MaterialExtension extends BaseEntity {

    private Long extId;

    private Long materialId;

    private String attrKey;

    private String attrValue;
}