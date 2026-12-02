package com.wms.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class WarehouseResponse {

    private Long warehouseId;

    private Long companyId;

    private String warehouseCode;

    private String warehouseName;

    private String address;

    private String manager;

    private Integer status;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}