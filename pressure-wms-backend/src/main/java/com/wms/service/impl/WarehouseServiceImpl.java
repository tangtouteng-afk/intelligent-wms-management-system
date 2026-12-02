package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.*;
import com.wms.entity.Warehouse;
import com.wms.entity.Storage;
import com.wms.entity.Location;
import com.wms.mapper.WarehouseMapper;
import com.wms.mapper.StorageMapper;
import com.wms.mapper.LocationMapper;
import com.wms.service.BasicDataCacheService;
import com.wms.service.WarehouseService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.Map;
import java.util.List;
import java.util.stream.Collectors;

@Log4j2
@Service
@RequiredArgsConstructor
public class WarehouseServiceImpl implements WarehouseService {

    private final WarehouseMapper warehouseMapper;
    private final StorageMapper storageMapper;
    private final LocationMapper locationMapper;
    private final BasicDataCacheService basicDataCacheService;

    // ========== 库房 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public WarehouseResponse createWarehouse(WarehouseRequest request) {
        log.info("创建库房，编码：{}", request.getWarehouseCode());
        if (warehouseMapper.selectByCode(request.getWarehouseCode()) != null) {
            throw new BusinessException("库房编码已存在");
        }
        Warehouse entity = new Warehouse();
        BeanUtils.copyProperties(request, entity);
        entity.setStatus(1);
        warehouseMapper.insert(entity);
        WarehouseResponse response = new WarehouseResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    @Override
    public WarehouseResponse getWarehouseById(Long id) {
        Warehouse entity = warehouseMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("库房不存在");
        }
        WarehouseResponse response = new WarehouseResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    @Override
    public PageResult<WarehouseResponse> pageWarehouse(Integer pageNum, Integer pageSize, String keyword) {
        int offset = (pageNum - 1) * pageSize;
        List<Warehouse> list = warehouseMapper.selectPage(offset, pageSize, keyword);
        Long total = warehouseMapper.count(keyword);
        List<WarehouseResponse> responses = list.stream().map(entity -> {
            WarehouseResponse response = new WarehouseResponse();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());
        return PageResult.of(total, responses, pageNum, pageSize);
    }

    @Override
    public List<WarehouseResponse> listAllWarehouses() {
        return warehouseMapper.selectAll().stream().map(entity -> {
            WarehouseResponse response = new WarehouseResponse();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateWarehouse(WarehouseRequest request) {
        if (request.getWarehouseId() == null) {
            throw new BusinessException("库房ID不能为空");
        }
        Warehouse entity = warehouseMapper.selectById(request.getWarehouseId());
        if (entity == null) {
            throw new BusinessException("库房不存在");
        }
        BeanUtils.copyProperties(request, entity);
        return warehouseMapper.update(entity) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteWarehouse(Long id) {
        getWarehouseById(id);
        if (!storageMapper.selectByWarehouseId(id).isEmpty()) {
            throw new BusinessException("该库房下存在仓库，请先删除仓库");
        }
        return warehouseMapper.deleteById(id) > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteWarehouseBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的库房");
        }
        return warehouseMapper.deleteBatch(ids) > 0;
    }

    // ========== 仓库 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public StorageResponse createStorage(StorageRequest request) {
        log.info("创建仓库，编码：{}", request.getStorageCode());
        Storage entity = new Storage();
        BeanUtils.copyProperties(request, entity);
        entity.setStatus(1);
        storageMapper.insert(entity);
        basicDataCacheService.evictStorage(entity.getStorageId());
        StorageResponse response = new StorageResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    @Override
    public StorageResponse getStorageById(Long id) {
        Storage entity = basicDataCacheService.getStorage(id);
        if (entity == null) {
            throw new BusinessException("仓库不存在");
        }
        StorageResponse response = new StorageResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    @Override
    public List<StorageResponse> listStoragesByWarehouse(Long warehouseId) {
        return storageMapper.selectByWarehouseId(warehouseId).stream().map(entity -> {
            StorageResponse response = new StorageResponse();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());
    }

    @Override
    public List<StorageResponse> listAllStorages() {
        return storageMapper.selectAll().stream().map(entity -> {
            StorageResponse response = new StorageResponse();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateStorage(StorageRequest request) {
        if (request.getStorageId() == null) {
            throw new BusinessException("仓库ID不能为空");
        }
        Storage entity = storageMapper.selectById(request.getStorageId());
        if (entity == null) {
            throw new BusinessException("仓库不存在");
        }
        BeanUtils.copyProperties(request, entity);
        boolean updated = storageMapper.update(entity) > 0;
        if (updated) {
            basicDataCacheService.evictStorage(entity.getStorageId());
        }
        return updated;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteStorage(Long id) {
        getStorageById(id);
        if (!locationMapper.selectByStorageId(id).isEmpty()) {
            throw new BusinessException("该仓库下存在库位，请先删除库位");
        }
        boolean deleted = storageMapper.deleteById(id) > 0;
        if (deleted) {
            basicDataCacheService.evictStorage(id);
        }
        return deleted;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteStorageBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的仓库");
        }
        boolean deleted = storageMapper.deleteBatch(ids) > 0;
        if (deleted) {
            basicDataCacheService.evictStorages(ids);
        }
        return deleted;
    }

    // ========== 库位 ==========

    @Override
    @Transactional(rollbackFor = Exception.class)
    public LocationResponse createLocation(LocationRequest request) {
        log.info("创建库位，编码：{}", request.getLocationCode());
        Location entity = new Location();
        BeanUtils.copyProperties(request, entity);
        entity.setIsOccupied(0);
        entity.setStatus(1);
        locationMapper.insert(entity);
        basicDataCacheService.evictLocation(entity.getLocationId());
        LocationResponse response = new LocationResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    @Override
    public LocationResponse getLocationById(Long id) {
        Location entity = basicDataCacheService.getLocation(id);
        if (entity == null) {
            throw new BusinessException("库位不存在");
        }
        LocationResponse response = new LocationResponse();
        BeanUtils.copyProperties(entity, response);
        return response;
    }

    @Override
    public List<LocationResponse> listLocationsByStorage(Long storageId) {
        return locationMapper.selectByStorageId(storageId).stream().map(entity -> {
            LocationResponse response = new LocationResponse();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());
    }

    @Override
    public List<LocationResponse> listAllLocations() {
        return locationMapper.selectAll().stream().map(entity -> {
            LocationResponse response = new LocationResponse();
            BeanUtils.copyProperties(entity, response);
            return response;
        }).collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateLocation(LocationRequest request) {
        if (request.getLocationId() == null) {
            throw new BusinessException("库位ID不能为空");
        }
        Location entity = locationMapper.selectById(request.getLocationId());
        if (entity == null) {
            throw new BusinessException("库位不存在");
        }
        Integer occupied = entity.getIsOccupied();
        BeanUtils.copyProperties(request, entity);
        // Occupancy is maintained by inventory operations, never by the structure form.
        entity.setIsOccupied(occupied);
        boolean updated = locationMapper.update(entity) > 0;
        if (updated) {
            basicDataCacheService.evictLocation(entity.getLocationId());
        }
        return updated;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteLocation(Long id) {
        getLocationById(id);
        boolean deleted = locationMapper.deleteById(id) > 0;
        if (deleted) {
            basicDataCacheService.evictLocation(id);
        }
        return deleted;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteLocationBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的库位");
        }
        boolean deleted = locationMapper.deleteBatch(ids) > 0;
        if (deleted) {
            basicDataCacheService.evictLocations(ids);
        }
        return deleted;
    }

        // ========== 树形结构 ==========

    @Override
    public List<WarehouseStructureResponse> getStructure() {
        List<Warehouse> warehouses = warehouseMapper.selectAll();
        Map<Long, List<Storage>> storagesByWarehouse = storageMapper.selectAll().stream()
                .collect(Collectors.groupingBy(Storage::getWarehouseId));
        Map<Long, List<Location>> locationsByStorage = locationMapper.selectAll().stream()
                .collect(Collectors.groupingBy(Location::getStorageId));
        return warehouses.stream().map(warehouse -> {
            WarehouseStructureResponse response = new WarehouseStructureResponse();
            response.setWarehouseId(warehouse.getWarehouseId());
            response.setWarehouseCode(warehouse.getWarehouseCode());
            response.setWarehouseName(warehouse.getWarehouseName());
            response.setStorages(storagesByWarehouse.getOrDefault(warehouse.getWarehouseId(), Collections.emptyList())
                    .stream().map(storage -> toStorageStructure(storage, locationsByStorage))
                    .collect(Collectors.toList()));
            return response;
        }).collect(Collectors.toList());
    }

    private WarehouseStructureResponse.StorageStructure toStorageStructure(
            Storage storage, Map<Long, List<Location>> locationsByStorage) {
        WarehouseStructureResponse.StorageStructure response = new WarehouseStructureResponse.StorageStructure();
        response.setStorageId(storage.getStorageId());
        response.setStorageCode(storage.getStorageCode());
        response.setStorageName(storage.getStorageName());
        response.setStorageType(storage.getStorageType());
        response.setLocations(locationsByStorage.getOrDefault(storage.getStorageId(), Collections.emptyList())
                .stream().map(this::toLocationStructure).collect(Collectors.toList()));
        return response;
    }

    private WarehouseStructureResponse.LocationStructure toLocationStructure(Location location) {
        WarehouseStructureResponse.LocationStructure response = new WarehouseStructureResponse.LocationStructure();
        response.setLocationId(location.getLocationId());
        response.setLocationCode(location.getLocationCode());
        response.setLocationName(location.getLocationName());
        response.setIsOccupied(location.getIsOccupied());
        return response;
    }
}
