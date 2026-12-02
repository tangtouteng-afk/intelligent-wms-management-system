package com.wms.service;

import com.wms.common.PageResult;
import com.wms.dto.*;
import java.util.List;

public interface WarehouseService {

    List<WarehouseStructureResponse> getStructure(); 

    // ========== 库房 ==========
    WarehouseResponse createWarehouse(WarehouseRequest request);
    WarehouseResponse getWarehouseById(Long id);
    PageResult<WarehouseResponse> pageWarehouse(Integer pageNum, Integer pageSize, String keyword);
    List<WarehouseResponse> listAllWarehouses();
    boolean updateWarehouse(WarehouseRequest request);
    boolean deleteWarehouse(Long id);
    boolean deleteWarehouseBatch(List<Long> ids);

    // ========== 仓库 ==========
    StorageResponse createStorage(StorageRequest request);
    StorageResponse getStorageById(Long id);
    List<StorageResponse> listStoragesByWarehouse(Long warehouseId);
    List<StorageResponse> listAllStorages();
    boolean updateStorage(StorageRequest request);
    boolean deleteStorage(Long id);
    boolean deleteStorageBatch(List<Long> ids);

    // ========== 库位 ==========
    LocationResponse createLocation(LocationRequest request);
    LocationResponse getLocationById(Long id);
    List<LocationResponse> listLocationsByStorage(Long storageId);
    List<LocationResponse> listAllLocations();
    boolean updateLocation(LocationRequest request);
    boolean deleteLocation(Long id);
    boolean deleteLocationBatch(List<Long> ids);
}