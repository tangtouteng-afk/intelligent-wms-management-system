package com.wms.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SupplierResponse {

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

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}