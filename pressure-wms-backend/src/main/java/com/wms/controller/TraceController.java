package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.BatchRelationshipRequest;
import com.wms.dto.TraceRequest;
import com.wms.dto.TraceResponse;
import com.wms.service.TraceService;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;
import java.util.List;

/**
 * 追溯管理 Controller
 */
@RestController
@RequestMapping("/api/trace")
public class TraceController {

    @Autowired
    private TraceService traceService;

    /**
     * 创建追溯记录
     */
    @PostMapping
    @RequiresPermissions("inventory:trace:create")
    public Result<Void> createTrace(@Valid @RequestBody TraceRequest request) {
        traceService.createTrace(request);
        return Result.success();
    }

    /**
     * 根据追溯编号查询
     */
    @GetMapping("/trace-no/{traceNo}")
    @RequiresPermissions("inventory:trace:query")
    public Result<TraceResponse> getByTraceNo(@PathVariable String traceNo) {
        TraceResponse response = traceService.getByTraceNo(traceNo);
        return Result.success(response);
    }

    /**
     * 根据成品ID查询追溯记录
     */
    @GetMapping("/product/{productId}")
    @RequiresPermissions("inventory:trace:query")
    public Result<TraceResponse> getByProductId(@PathVariable Long productId) {
        TraceResponse response = traceService.getByProductId(productId);
        return Result.success(response);
    }

    /**
     * 分页查询追溯记录
     */
    @GetMapping("/list")
    @RequiresPermissions("inventory:trace:query")
    public Result<PageResult<TraceResponse>> listTraces(TraceRequest request) {
        PageResult<TraceResponse> result = traceService.listTraces(request);
        return Result.success(result);
    }

    /**
     * 根据批次号查询追溯记录
     */
    @GetMapping("/batch/{batchNo}")
    @RequiresPermissions("inventory:trace:query")
    public Result<List<TraceResponse>> getByBatchNo(@PathVariable String batchNo) {
        List<TraceResponse> list = traceService.getByBatchNo(batchNo);
        return Result.success(list);
    }

    /**
     * 根据生产工单号查询追溯记录
     */
    @GetMapping("/work-order/{workOrderNo}")
    @RequiresPermissions("inventory:trace:query")
    public Result<List<TraceResponse>> getByWorkOrderNo(@PathVariable String workOrderNo) {
        List<TraceResponse> list = traceService.getByWorkOrderNo(workOrderNo);
        return Result.success(list);
    }

    /**
     * 完整追溯：根据成品ID获取完整追溯链
     */
    @GetMapping("/full/{productId}")
    @RequiresPermissions("inventory:trace:query")
    public Result<TraceResponse> getFullTraceByProductId(@PathVariable Long productId) {
        TraceResponse response = traceService.getFullTraceByProductId(productId);
        return Result.success(response);
    }

    /**
     * 自动预览推导某成品的上下游单号（供新增追溯弹窗选成品后一键填充）
     */
    @GetMapping("/auto-preview/{productId}")
    @RequiresPermissions("inventory:trace:query")
    public Result<TraceResponse> previewAutoTrace(@PathVariable Long productId) {
        TraceResponse response = traceService.previewAutoTraceByProductId(productId);
        return Result.success(response);
    }

    /**
     * 删除追溯记录
     */
    @DeleteMapping("/{id}")
    @RequiresPermissions("inventory:trace:delete")
    public Result<Void> deleteTrace(@PathVariable Long id) {
        traceService.deleteTrace(id);
        return Result.success();
    }

    /**
     * 添加批次关系
     */
    @PostMapping("/batch-relationship")
    @RequiresPermissions("inventory:trace:create")
    public Result<Void> addBatchRelationship(@Valid @RequestBody BatchRelationshipRequest request) {
        traceService.addBatchRelationship(request);
        return Result.success();
    }

    /**
     * 根据父批次号查询（正向追溯）
     */
    @GetMapping("/batch-relationship/parent/{parentBatchNo}")
    @RequiresPermissions("inventory:trace:query")
    public Result<List<TraceResponse.BatchRelationResponse>> getByParentBatchNo(@PathVariable String parentBatchNo) {
        List<TraceResponse.BatchRelationResponse> list = traceService.getByParentBatchNo(parentBatchNo);
        return Result.success(list);
    }

    /**
     * 根据子批次号查询（反向追溯）
     */
    @GetMapping("/batch-relationship/child/{childBatchNo}")
    @RequiresPermissions("inventory:trace:query")
    public Result<List<TraceResponse.BatchRelationResponse>> getByChildBatchNo(@PathVariable String childBatchNo) {
        List<TraceResponse.BatchRelationResponse> list = traceService.getByChildBatchNo(childBatchNo);
        return Result.success(list);
    }

    /**
     * 分页查询批次关系
     */
    @GetMapping("/batch-relationship/list")
    @RequiresPermissions("inventory:trace:query")
    public Result<PageResult<TraceResponse.BatchRelationResponse>> listBatchRelationships(
            @RequestParam(required = false) String parentBatchNo,
            @RequestParam(required = false) String childBatchNo,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        PageResult<TraceResponse.BatchRelationResponse> result =
                traceService.listBatchRelationships(parentBatchNo, childBatchNo, page, size);
        return Result.success(result);
    }

    /**
     * 批量删除批次关系
     */
    @DeleteMapping("/batch-relationship/batch")
    @RequiresPermissions("inventory:trace:delete")
    public Result<Void> deleteBatchRelationship(@RequestBody List<Long> ids) {
        traceService.deleteBatchRelationship(ids);
        return Result.success();
    }

    /**
     * 删除单个批次关系
     */
    @DeleteMapping("/batch-relationship/{id}")
    @RequiresPermissions("inventory:trace:delete")
    public Result<Void> deleteBatchRelationshipById(@PathVariable Long id) {
        traceService.deleteBatchRelationship(List.of(id));
        return Result.success();
    }
}