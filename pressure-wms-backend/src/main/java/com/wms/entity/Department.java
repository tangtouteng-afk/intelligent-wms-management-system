package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 部门表 entity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class Department extends BaseEntity {

    private Long deptId;

    private Long companyId;

    private String deptCode;

    private String deptName;

    /** 上级部门ID（树形结构） */
    private Long parentDeptId;
}