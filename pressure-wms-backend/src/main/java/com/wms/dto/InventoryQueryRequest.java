package com.wms.dto;

import lombok.Data;

@Data
public class InventoryQueryRequest {

    private Long materialId;

    private String materialCode;

    private String materialName;

    private Long locationId;

    private Long storageId;

    private String batchNo;

    private String category;

    private String status;
}
