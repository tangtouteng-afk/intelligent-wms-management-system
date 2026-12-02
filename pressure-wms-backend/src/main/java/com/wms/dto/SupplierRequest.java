package com.wms.dto;

import lombok.Data;

@Data
public class SupplierRequest {

    private Long supplierId;

    private String supplierCode;

    private String supplierName;

    private String contactPerson;

    private String contactPhone;

    private String address;

    private String taxId;

    private String bankAccount;

    private Integer rating;

    private Integer status;
}