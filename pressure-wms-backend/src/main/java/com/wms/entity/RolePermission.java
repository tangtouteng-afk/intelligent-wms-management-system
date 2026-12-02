package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 角色权限关联表 entity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RolePermission extends BaseEntity {

    private Long id;

    private Long roleId;

    private Long permId;
}