package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.InventoryQueryRequest;
import com.wms.dto.InventoryResponse;
import com.wms.dto.InventoryTransactionResponse;
import com.wms.dto.InventoryWarningConfigRequest;
import com.wms.dto.InventoryWarningConfigResponse;
import com.wms.dto.InventoryWarning;
import com.wms.service.InventoryService;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.math.BigDecimal;
import java.util.List;

/**
 * 库存管理 Controller
 */
@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    @Autowired
    private InventoryService inventoryService;

    /**
     * 分页查询库存列表
     */
    @GetMapping("/list")
    @RequiresPermissions("inventory:stock:query")
    public Result<PageResult<InventoryResponse>> list(@Valid InventoryQueryRequest request,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "10") int size) {
        PageResult<InventoryResponse> result = inventoryService.list(request, page, size);
        return Result.success(result);
    }

    /**
     * 根据ID查询库存
     */
    @GetMapping("/{id}")
    @RequiresPermissions("inventory:stock:query")
    public Result<InventoryResponse> getById(@PathVariable("id") Long id) {
        InventoryResponse response = inventoryService.getById(id);
        return Result.success(response);
    }

    /**
     * 入库操作
     */
    @PostMapping("/inbound")
    @RequiresPermissions("inventory:stock:adjust")
    public Result<Void> inbound(@RequestParam Long materialId,
                                @RequestParam Long locationId,
                                @RequestParam String batchNo,
                                @RequestParam BigDecimal quantity,
                                @RequestParam String referenceType,
                                @RequestParam Long referenceId,
                                @RequestParam Long operatorId) {
        inventoryService.inbound(materialId, locationId, batchNo, quantity, referenceType, referenceId, operatorId);
        return Result.success();
    }

    /**
     * 出库操作
     */
    @PostMapping("/outbound")
    @RequiresPermissions("inventory:stock:adjust")
    public Result<Void> outbound(@RequestParam Long materialId,
                                 @RequestParam Long locationId,
                                 @RequestParam String batchNo,
                                 @RequestParam BigDecimal quantity,
                                 @RequestParam String referenceType,
                                 @RequestParam Long referenceId,
                                 @RequestParam Long operatorId) {
        inventoryService.outbound(materialId, locationId, batchNo, quantity, referenceType, referenceId, operatorId);
        return Result.success();
    }

    /**
     * 锁定库存
     */
    @PostMapping("/lock")
    @RequiresPermissions("inventory:stock:adjust")
    public Result<Void> lockStock(@RequestParam Long materialId,
                                  @RequestParam Long locationId,
                                  @RequestParam String batchNo,
                                  @RequestParam BigDecimal quantity,
                                  @RequestParam Long operatorId,
                                  @RequestParam String referenceType,
                                  @RequestParam Long referenceId) {
        inventoryService.lockStock(materialId, locationId, batchNo, quantity, operatorId, referenceType, referenceId);
        return Result.success();
    }

    /**
     * 解锁库存
     */
    @PostMapping("/unlock")
    @RequiresPermissions("inventory:stock:adjust")
    public Result<Void> unlockStock(@RequestParam Long materialId,
                                    @RequestParam Long locationId,
                                    @RequestParam String batchNo,
                                    @RequestParam BigDecimal quantity,
                                    @RequestParam Long operatorId,
                                    @RequestParam String referenceType,
                                    @RequestParam Long referenceId) {
        inventoryService.unlockStock(materialId, locationId, batchNo, quantity, operatorId, referenceType, referenceId);
        return Result.success();
    }

    /**
     * 库存调整
     */
    @PutMapping("/adjust/{id}")
    @RequiresPermissions("inventory:stock:adjust")
    public Result<Void> adjustStock(@PathVariable("id") Long id,
                                    @RequestParam BigDecimal quantity,
                                    @RequestParam(required = false) String remark,
                                    @RequestParam(required = false) Long operatorId,
                                    @RequestParam(defaultValue = "0") Long referenceId) {
        inventoryService.adjustStock(id, quantity, remark, com.wms.util.ShiroUtils.getCurrentUserId(), referenceId);
        return Result.success();
    }

    /**
     * 分页查询库存流水
     */
    @GetMapping("/transactions")
    @RequiresPermissions("inventory:stock:query")
    public Result<PageResult<InventoryTransactionResponse>> listTransactions(@Valid InventoryQueryRequest request,
                                                                              @RequestParam(defaultValue = "1") int page,
                                                                              @RequestParam(defaultValue = "10") int size) {
        PageResult<InventoryTransactionResponse> result = inventoryService.listTransactions(request, page, size);
        return Result.success(result);
    }

    /**
     * 查询预警配置列表
     */
    @GetMapping("/warning-configs")
    @RequiresPermissions("inventory:stock:query")
    public Result<List<InventoryWarningConfigResponse>> listWarningConfigs() {
        List<InventoryWarningConfigResponse> list = inventoryService.listWarningConfigs();
        return Result.success(list);
    }

    /**
     * 保存预警配置
     */
    @PostMapping("/warning-config")
    @RequiresPermissions("inventory:stock:adjust")
    public Result<Void> saveWarningConfig(@Valid @RequestBody InventoryWarningConfigRequest request) {
        inventoryService.saveWarningConfig(request);
        return Result.success();
    }

    /**
     * 更新预警配置
     */
    @PutMapping("/warning-config")
    @RequiresPermissions("inventory:stock:adjust")
    public Result<Void> updateWarningConfig(@Valid @RequestBody InventoryWarningConfigRequest request) {
        inventoryService.updateWarningConfig(request);
        return Result.success();
    }

    /**
     * 检查库存预警
     */
    @GetMapping("/check-warnings")
    @RequiresPermissions("inventory:stock:query")
    public Result<List<InventoryResponse>> checkWarnings() {
        List<InventoryResponse> list = inventoryService.checkWarnings();
        return Result.success(list);
    }

    /**
     * 获取库存预警列表
     */
    @GetMapping("/warnings")
    @RequiresPermissions("inventory:stock:query")
    public Result<List<InventoryWarning>> getWarnings() {
        return Result.success(inventoryService.getInventoryWarnings());
    }
}
