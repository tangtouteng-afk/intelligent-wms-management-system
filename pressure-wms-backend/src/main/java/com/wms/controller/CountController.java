package com.wms.controller;

import com.wms.dto.CountActualRequest;
import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.CountCreateRequest;
import com.wms.entity.InventoryCount;
import com.wms.service.CountService;
import lombok.RequiredArgsConstructor;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/count")
@RequiredArgsConstructor
public class CountController {

    private final CountService countService;

    // ==================== 基础 CRUD ====================

    @PostMapping("/create")
    @RequiresPermissions("inventory:count:edit")
    public Result<Long> create(@RequestBody CountCreateRequest request) {
        if (request.getCount() == null) {
            return Result.error(400, "盘点单信息不能为空");
        }
        if (request.getDetails() == null || request.getDetails().isEmpty()) {
            return Result.error(400, "盘点明细不能为空");
        }
        request.getCount().setOperatorId(com.wms.util.ShiroUtils.getCurrentUserId());
        Long countId = countService.createCount(request.getCount(), request.getDetails());
        return Result.success(countId);
    }

    @PutMapping("/update")
    @RequiresPermissions("inventory:count:edit")
    public Result<Void> update(@RequestBody CountCreateRequest request) {
        if (request.getCount() == null || request.getCount().getCountId() == null) {
            return Result.error(400, "盘点单ID不能为空");
        }
        countService.updateCount(request.getCount(), request.getDetails());
        return Result.success();
    }

    @DeleteMapping("/delete/{countId}")
    @RequiresPermissions("inventory:count:edit")
    public Result<Void> delete(@PathVariable Long countId) {
        countService.deleteCount(countId);
        return Result.success();
    }

    @GetMapping("/detail/{countId}")
    @RequiresPermissions("inventory:stock:query")
    public Result<InventoryCount> detail(@PathVariable Long countId) {
        return Result.success(countService.getCountDetail(countId));
    }

    @GetMapping("/page")
    @RequiresPermissions("inventory:stock:query")
    public Result<PageResult<InventoryCount>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String countNo,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String countType,
            @RequestParam(required = false) Long storageId) {

        List<InventoryCount> list = countService.listPage(pageNum, pageSize, countNo, status, countType, storageId);
        int total = countService.count(countNo, status, countType, storageId);
        return Result.success(PageResult.of((long) total, list, pageNum, pageSize));
    }

    @PostMapping("/cancel/{countId}")
    @RequiresPermissions("inventory:count:edit")
    public Result<Void> cancel(@PathVariable Long countId, @RequestParam(required = false) String reason) {
        countService.cancelCount(countId, reason);
        return Result.success();
    }

    // ==================== 盘点操作 ====================

    @PostMapping("/start/{countId}")
    @RequiresPermissions("inventory:count:input")
    public Result<Void> start(@PathVariable Long countId) {
        countService.startCount(countId);
        return Result.success();
    }

    @PostMapping("/input-actual/{countId}")
    @RequiresPermissions("inventory:count:input")
    public Result<Void> inputActual(@PathVariable Long countId,
                                    @RequestBody List<CountActualRequest> actualList) {
        countService.inputActualQuantities(countId, actualList);
        return Result.success();
    }

    @PostMapping("/review/{countId}")
    @RequiresPermissions("inventory:count:review")
    public Result<Void> review(@PathVariable Long countId,
                               @RequestParam String reviewStatus,
                               @RequestParam(required = false) String diffReason) {
        countService.reviewCount(countId, reviewStatus, diffReason);
        return Result.success();
    }

    @PostMapping("/complete/{countId}")
    @RequiresPermissions("inventory:count:review")
    public Result<Void> complete(@PathVariable Long countId) {
        countService.completeCount(countId);
        return Result.success();
    }

    // ==================== 关联功能 ====================

    @GetMapping("/count-by-storage/{storageId}")
    @RequiresPermissions("inventory:stock:query")
    public Result<Integer> countByStorage(@PathVariable Long storageId) {
        return Result.success(countService.countByStorageId(storageId));
    }

    @GetMapping("/count-by-status")
    @RequiresPermissions("inventory:stock:query")
    public Result<Map<String, Long>> countByStatus() {
        return Result.success(countService.countByStatus());
    }
}
