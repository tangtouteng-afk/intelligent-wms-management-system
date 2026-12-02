package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.OutboundRequest;
import com.wms.dto.OutboundResponse;
import com.wms.service.OutboundService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

@Log4j2
@RestController
@RequestMapping("/api/outbound")
@RequiredArgsConstructor
public class OutboundController {

    private final OutboundService outboundService;

    /**
     * 创建出库单
     */
    @PostMapping("/create")
    @RequiresPermissions("outbound:manage:create")
    public Result<OutboundResponse> create(@Valid @RequestBody OutboundRequest request) {
        return Result.success(outboundService.create(request));
    }

    /**
     * 查询出库单详情
     */
    @GetMapping("/{id}")
    @RequiresPermissions("outbound:manage:list")
    public Result<OutboundResponse> getById(@PathVariable Long id) {
        return Result.success(outboundService.getById(id));
    }

    /**
     * 分页查询出库单
     */
    @GetMapping("/page")
    @RequiresPermissions("outbound:manage:list")
    public Result<PageResult<OutboundResponse>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String outboundType) {
        return Result.success(outboundService.page(pageNum, pageSize, keyword, outboundType));
    }

    /**
     * 更新出库单
     */
    @PutMapping("/update")
    @RequiresPermissions("outbound:manage:create")
    public Result<Boolean> update(@Valid @RequestBody OutboundRequest request) {
        return Result.success(outboundService.update(request));
    }

    /**
     * 确认出库
     */
    @PutMapping("/{id}/confirm")
    @RequiresPermissions("outbound:manage:confirm")
    public Result<Boolean> confirm(@PathVariable Long id) {
        return Result.success(outboundService.confirm(id));
    }

    /**
     * 取消出库
     */
    @PutMapping("/{id}/cancel")
    @RequiresPermissions("outbound:manage:create")
    public Result<Boolean> cancel(@PathVariable Long id) {
        return Result.success(outboundService.cancel(id));
    }

    /**
     * 删除出库单
     */
    @DeleteMapping("/{id}")
    @RequiresPermissions("outbound:manage:create")
    public Result<Boolean> delete(@PathVariable Long id) {
        return Result.success(outboundService.delete(id));
    }

    /**
     * 批量删除出库单
     */
    @DeleteMapping("/batch")
    @RequiresPermissions("outbound:manage:create")
    public Result<Boolean> deleteBatch(@RequestBody List<Long> ids) {
        return Result.success(outboundService.deleteBatch(ids));
    }

    /**
     * 修改出库状态
     */
    @PutMapping("/{id}/status")
    @RequiresPermissions("outbound:manage:confirm")
    public Result<Boolean> updateStatus(@PathVariable Long id, @RequestParam String status) {
        return Result.success(outboundService.updateStatus(id, status));
    }

    /**
     * 修改同步状态
     */
    @PutMapping("/{id}/sync-status")
    @RequiresPermissions("outbound:manage:create")
    public Result<Boolean> updateSyncStatus(@PathVariable Long id, @RequestParam String syncStatus) {
        return Result.success(outboundService.updateSyncStatus(id, syncStatus));
    }
}