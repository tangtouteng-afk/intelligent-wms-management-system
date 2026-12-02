package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 权限表 entity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class Permission extends BaseEntity {

    private Long permId;

    private String permCode;

    private String permName;

    /** menu/button/api */
    private String resourceType;

    private String resourceUrl;

    private Long parentPermId;
}