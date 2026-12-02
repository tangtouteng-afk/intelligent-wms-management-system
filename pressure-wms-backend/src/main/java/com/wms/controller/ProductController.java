package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.*;
import com.wms.entity.ErpSyncLog;
import com.wms.entity.MesSyncLog;
import com.wms.entity.ProductQcRecord;
import com.wms.service.ProductService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Log4j2
@RestController
@RequestMapping("/api/product")
@RequiredArgsConstructor
public class ProductController {

    private final ProductService productService;

    // ==================== 成品管理 ====================

    @PostMapping("/create")
    @RequiresPermissions("outbound:product:create")
    public Result<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
        return Result.success(productService.create(request));
    }

    @PutMapping("/update")
    @RequiresPermissions("outbound:product:create")
    public Result<Void> update(@Valid @RequestBody ProductRequest request) {
        productService.update(request);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @RequiresPermissions("outbound:product:create")
    public Result<Void> delete(@PathVariable Long id) {
        productService.delete(id);
        return Result.success();
    }

    @GetMapping("/{id}")
    @RequiresPermissions("outbound:product:list")
    public Result<ProductResponse> getById(@PathVariable Long id) {
        return Result.success(productService.getById(id));
    }

    @GetMapping("/serial/{serialNo}")
    @RequiresPermissions("outbound:product:list")
    public Result<ProductResponse> getBySerialNo(@PathVariable String serialNo) {
        return Result.success(productService.getBySerialNo(serialNo));
    }

    @GetMapping("/page")
    @RequiresPermissions("outbound:product:list")
    public Result<PageResult<ProductResponse>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String serialNo,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String qcResult,
            @RequestParam(required = false) Long materialId,
            @RequestParam(required = false) String productionBatchNo) {
        return Result.success(productService.page(pageNum, pageSize, serialNo, status, qcResult, materialId, productionBatchNo));
    }

    @PutMapping("/{id}/status")
    @RequiresPermissions("outbound:product:create")
    public Result<Void> changeStatus(@PathVariable Long id, @RequestParam String status) {
        productService.changeStatus(id, status);
        return Result.success();
    }

    // ==================== 成品质检 ====================

    @PostMapping("/qc")
    @RequiresPermissions("outbound:product:qc")
    public Result<ProductResponse> qc(@Valid @RequestBody ProductQcRequest request) {
        return Result.success(productService.qc(request));
    }

    @GetMapping("/qc/{productId}")
    @RequiresPermissions("outbound:product:list")
    public Result<List<ProductQcRecord>> getQcRecords(@PathVariable Long productId) {
        return Result.success(productService.getQcRecords(productId));
    }

    /**
     * 删除质检记录
     */
    @DeleteMapping("/qc/{qcId}")
    @RequiresPermissions("outbound:product:qc")
    public Result<Void> deleteQcRecord(@PathVariable Long qcId) {
        productService.deleteQcRecord(qcId);
        return Result.success();
    }

    // ==================== ERP同步日志 ====================

    @PostMapping("/erp-log")
    @RequiresPermissions("integration:sync:write")
    public Result<Long> createErpLog(@Valid @RequestBody ErpSyncLogRequest request) {
        return Result.success(productService.createErpLog(request));
    }

    @PutMapping("/erp-log/{id}/status")
    @RequiresPermissions("integration:sync:write")
    public Result<Void> updateErpLogStatus(
            @PathVariable Long id,
            @RequestParam String syncStatus,
            @RequestParam(required = false) String responseData,
            @RequestParam(required = false) String errorMessage) {
        productService.updateErpLogStatus(id, syncStatus, responseData, errorMessage);
        return Result.success();
    }

    @GetMapping("/erp-log/page")
    @RequiresPermissions("outbound:product:list")
    public Result<PageResult<ErpSyncLog>> pageErpLogs(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String syncType,
            @RequestParam(required = false) String syncDirection,
            @RequestParam(required = false) String syncStatus,
            @RequestParam(required = false) String referenceNo) {
        return Result.success(productService.pageErpLogs(pageNum, pageSize, syncType, syncDirection, syncStatus, referenceNo));
    }

    // ==================== MES同步日志 ====================

    @PostMapping("/mes-log")
    @RequiresPermissions("integration:sync:write")
    public Result<Long> createMesLog(@Valid @RequestBody MesSyncLogRequest request) {
        return Result.success(productService.createMesLog(request));
    }

    @PutMapping("/mes-log/{id}/status")
    @RequiresPermissions("integration:sync:write")
    public Result<Void> updateMesLogStatus(
            @PathVariable Long id,
            @RequestParam String syncStatus,
            @RequestParam(required = false) String responseData,
            @RequestParam(required = false) String errorMessage) {
        productService.updateMesLogStatus(id, syncStatus, responseData, errorMessage);
        return Result.success();
    }

    @GetMapping("/mes-log/page")
    @RequiresPermissions("outbound:product:list")
    public Result<PageResult<MesSyncLog>> pageMesLogs(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String syncType,
            @RequestParam(required = false) String syncDirection,
            @RequestParam(required = false) String syncStatus,
            @RequestParam(required = false) String referenceNo) {
        return Result.success(productService.pageMesLogs(pageNum, pageSize, syncType, syncDirection, syncStatus, referenceNo));
    }
}