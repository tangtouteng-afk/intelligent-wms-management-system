package com.wms.dto;

import lombok.Data;

import java.util.List;

/**
 * 仓库结构树形展示响应
 */
@Data
public class WarehouseStructureResponse {

    private Long warehouseId;
    private String warehouseCode;
    private String warehouseName;
    private List<StorageStructure> storages;

    @Data
    public static class StorageStructure {
        private Long storageId;
        private String storageCode;
        private String storageName;
        private String storageType;
        private List<LocationStructure> locations;
    }

    @Data
    public static class LocationStructure {
        private Long locationId;
        private String locationCode;
        private String locationName;
        private Integer isOccupied;
        private String materialName; // 占用时显示物料名称
        private String batchNo;      // 批次号
    }
}