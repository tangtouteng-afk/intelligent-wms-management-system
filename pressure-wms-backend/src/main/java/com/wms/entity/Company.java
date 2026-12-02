package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 企业表 entity
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class Company extends BaseEntity {

    private Long companyId;

    private String companyCode;

    private String companyName;

    private String address;

    private String contactPhone;
}