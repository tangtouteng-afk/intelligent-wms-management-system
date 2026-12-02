package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色表 entity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class Role extends BaseEntity {

    private Long roleId;

    private String roleCode;

    private String roleName;

    private String description;
}