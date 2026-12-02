package com.wms.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class StorageResponse {

    private Long storageId;

    private Long warehouseId;

    private String storageCode;

    private String storageName;

    private String storageType;

    private Integer status;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}