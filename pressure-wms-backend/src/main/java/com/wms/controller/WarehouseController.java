package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.*;
import com.wms.service.WarehouseService;
import com.wms.service.CompanyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Log4j2
@RestController
@RequestMapping("/api/warehouse")
@RequiredArgsConstructor
public class WarehouseController {

    private final WarehouseService warehouseService;
    private final CompanyService companyService;

    @GetMapping("/company-options")
    @RequiresPermissions("basic:warehouse:list")
    public Result<List<Map<String, Object>>> companyOptions() {
        return Result.success(companyService.listAll().stream()
                .map(company -> Map.<String, Object>of("companyId", company.getCompanyId(),
                        "companyName", company.getCompanyName()))
                .collect(Collectors.toList()));
    }

    // ========== 库房 ==========

    @PostMapping("/create")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<WarehouseResponse> createWarehouse(@Valid @RequestBody WarehouseRequest request) {
        return Result.success(warehouseService.createWarehouse(request));
    }
    // ========== 树形结构（必须放在 /{id} 之前） ==========
    @GetMapping("/structure")
    @RequiresPermissions("basic:warehouse:list")
    public Result<List<WarehouseStructureResponse>> getStructure() {
        return Result.success(warehouseService.getStructure());
    }
    
    @GetMapping("/{id}")
    @RequiresPermissions("basic:warehouse:list")
    public Result<WarehouseResponse> getWarehouseById(@PathVariable Long id) {
        return Result.success(warehouseService.getWarehouseById(id));
    }

    @GetMapping("/page")
    @RequiresPermissions("basic:warehouse:list")
    public Result<PageResult<WarehouseResponse>> pageWarehouse(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword) {
        return Result.success(warehouseService.pageWarehouse(pageNum, pageSize, keyword));
    }

    @GetMapping("/list")
    @RequiresPermissions("basic:warehouse:list")
    public Result<List<WarehouseResponse>> listAllWarehouses() {
        return Result.success(warehouseService.listAllWarehouses());
    }

    @PutMapping("/update")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<Boolean> updateWarehouse(@Valid @RequestBody WarehouseRequest request) {
        return Result.success(warehouseService.updateWarehouse(request));
    }

    @DeleteMapping("/{id}")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<Boolean> deleteWarehouse(@PathVariable Long id) {
        return Result.success(warehouseService.deleteWarehouse(id));
    }

    @DeleteMapping("/batch")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<Boolean> deleteWarehouseBatch(@RequestBody List<Long> ids) {
        return Result.success(warehouseService.deleteWarehouseBatch(ids));
    }

    // ========== 仓库 ==========

    @PostMapping("/storage/create")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<StorageResponse> createStorage(@Valid @RequestBody StorageRequest request) {
        return Result.success(warehouseService.createStorage(request));
    }

    @GetMapping("/storage/{id}")
    @RequiresPermissions("basic:warehouse:list")
    public Result<StorageResponse> getStorageById(@PathVariable Long id) {
        return Result.success(warehouseService.getStorageById(id));
    }

    @GetMapping("/storage/list")
    @RequiresPermissions("basic:warehouse:list")
    public Result<List<StorageResponse>> listStorages(@RequestParam(required = false) Long warehouseId) {
        if (warehouseId != null) {
            return Result.success(warehouseService.listStoragesByWarehouse(warehouseId));
        }
        return Result.success(warehouseService.listAllStorages());
    }

    @PutMapping("/storage/update")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<Boolean> updateStorage(@Valid @RequestBody StorageRequest request) {
        return Result.success(warehouseService.updateStorage(request));
    }

    @DeleteMapping("/storage/{id}")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<Boolean> deleteStorage(@PathVariable Long id) {
        return Result.success(warehouseService.deleteStorage(id));
    }

    @DeleteMapping("/storage/batch")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<Boolean> deleteStorageBatch(@RequestBody List<Long> ids) {
        return Result.success(warehouseService.deleteStorageBatch(ids));
    }

    // ========== 库位 ==========

    @PostMapping("/location/create")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<LocationResponse> createLocation(@Valid @RequestBody LocationRequest request) {
        return Result.success(warehouseService.createLocation(request));
    }

    @GetMapping("/location/{id}")
    @RequiresPermissions("basic:warehouse:list")
    public Result<LocationResponse> getLocationById(@PathVariable Long id) {
        return Result.success(warehouseService.getLocationById(id));
    }

    @GetMapping("/location/list")
    @RequiresPermissions("basic:warehouse:list")
    public Result<List<LocationResponse>> listLocations(@RequestParam(required = false) Long storageId) {
        if (storageId != null) {
            return Result.success(warehouseService.listLocationsByStorage(storageId));
        }
        return Result.success(warehouseService.listAllLocations());
    }

    @PutMapping("/location/update")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<Boolean> updateLocation(@Valid @RequestBody LocationRequest request) {
        return Result.success(warehouseService.updateLocation(request));
    }

    @DeleteMapping("/location/{id}")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<Boolean> deleteLocation(@PathVariable Long id) {
        return Result.success(warehouseService.deleteLocation(id));
    }

    @DeleteMapping("/location/batch")
    @RequiresPermissions("basic:warehouse:edit")
    public Result<Boolean> deleteLocationBatch(@RequestBody List<Long> ids) {
        return Result.success(warehouseService.deleteLocationBatch(ids));
    }
}
