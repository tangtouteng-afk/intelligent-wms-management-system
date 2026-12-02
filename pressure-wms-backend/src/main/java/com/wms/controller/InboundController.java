package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.InboundCreateRequest;
import com.wms.dto.InboundRequest;
import com.wms.dto.InboundResponse;
import com.wms.dto.QcRequest;
import com.wms.util.ShiroUtils;
import com.wms.entity.InboundDocument;
import com.wms.entity.InboundDetail;
import com.wms.entity.Material;
import com.wms.mapper.MaterialMapper;
import com.wms.service.InboundService;
import lombok.RequiredArgsConstructor;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/inbound")
@RequiredArgsConstructor
public class InboundController {

    private final InboundService inboundService;
    private final MaterialMapper materialMapper;

    // ==================== 基础 CRUD ====================

    @PostMapping("/create")
    @RequiresPermissions("purchase:inbound:create")
    public Result<Long> create(@RequestBody InboundCreateRequest request) {
        if (request.getDocument() == null) {
            return Result.error(400, "入库单信息不能为空");
        }
        if (request.getDetails() == null || request.getDetails().isEmpty()) {
            return Result.error(400, "入库单明细不能为空");
        }
        request.getDocument().setOperatorId(ShiroUtils.getCurrentUserId());
        Long inboundId = inboundService.createInbound(request.getDocument(), request.getDetails());
        return Result.success(inboundId);
    }

    @PutMapping("/update")
    @RequiresPermissions("purchase:inbound:create")
    public Result<Void> update(@RequestBody InboundCreateRequest request) {
        if (request.getDocument() == null || request.getDocument().getInboundId() == null) {
            return Result.error(400, "入库单ID不能为空");
        }
        inboundService.updateInbound(request.getDocument(), request.getDetails());
        return Result.success();
    }

    @DeleteMapping("/delete/{inboundId}")
    @RequiresPermissions("purchase:inbound:create")
    public Result<Void> delete(@PathVariable Long inboundId) {
        inboundService.deleteInbound(inboundId);
        return Result.success();
    }

    // ==================== 作废/撤销 ====================

    @PostMapping("/cancel/{inboundId}")
    @RequiresPermissions("purchase:inbound:create")
    public Result<Void> cancel(@PathVariable Long inboundId,
                               @RequestParam(required = false) String reason) {
        inboundService.cancelInbound(inboundId, reason);
        return Result.success();
    }

    @GetMapping("/detail/{inboundId}")
    @RequiresPermissions("purchase:inbound:list")
    public Result<InboundResponse> detail(@PathVariable Long inboundId) {
        InboundDocument doc = inboundService.getInboundDetail(inboundId);
        return Result.success(convertToResponse(doc));
    }

    @GetMapping("/page")
    @RequiresPermissions("purchase:inbound:list")
    public Result<PageResult<InboundResponse>> page(InboundRequest request) {
        // 设置默认值
        if (request.getPageNum() == null) request.setPageNum(1);
        if (request.getPageSize() == null) request.setPageSize(10);

        List<InboundDocument> list = inboundService.listPage(
                request.getPageNum(),
                request.getPageSize(),
                request.getInboundNo(),
                request.getStatus(),
                request.getInboundType(),
                request.getStorageId()
        );

        int total = inboundService.count(
                request.getInboundNo(),
                request.getStatus(),
                request.getInboundType(),
                request.getStorageId()
        );

        List<InboundResponse> responseList = list.stream()
                .map(this::convertToResponse)
                .collect(Collectors.toList());

        return Result.success(PageResult.of((long) total, responseList, request.getPageNum(), request.getPageSize()));
    }

    // ==================== 质检相关 ====================

    @PostMapping("/submit-qc/{inboundId}")
    @RequiresPermissions("purchase:inbound:create")
    public Result<Void> submitQc(@PathVariable Long inboundId) {
        inboundService.submitQc(inboundId);
        return Result.success();
    }

    @PostMapping("/execute-qc/{inboundId}")
    @RequiresPermissions("purchase:inbound:qc")
    public Result<Void> executeQc(@PathVariable Long inboundId,
                                  @RequestBody List<QcRequest> qcResults) {
        inboundService.executeQc(inboundId, qcResults);
        return Result.success();
    }

    @GetMapping("/all-qc-passed/{inboundId}")
    @RequiresPermissions("purchase:inbound:list")
    public Result<Boolean> allQcPassed(@PathVariable Long inboundId) {
        return Result.success(inboundService.isAllQcPassed(inboundId));
    }

    // ==================== 入库上架 ====================

    @PostMapping("/store/{inboundId}")
    @RequiresPermissions("purchase:inbound:store")
    public Result<Void> store(@PathVariable Long inboundId) {
        inboundService.storeInbound(inboundId, ShiroUtils.getCurrentUserId());
        return Result.success();
    }

    @PostMapping("/direct-store/{inboundId}")
    @RequiresPermissions("purchase:inbound:store")
    public Result<Void> directStore(@PathVariable Long inboundId) {
        inboundService.directStore(inboundId, ShiroUtils.getCurrentUserId());
        return Result.success();
    }

    // ==================== 关联功能 ====================

    @GetMapping("/by-po/{poId}")
    @RequiresPermissions("purchase:inbound:list")
    public Result<List<InboundDocument>> getByPoId(@PathVariable Long poId) {
        return Result.success(inboundService.getByPoId(poId));
    }

    @GetMapping("/count-by-status")
    @RequiresPermissions("purchase:inbound:list")
    public Result<Map<String, Long>> countByStatus() {
        return Result.success(inboundService.countByStatus());
    }

    @GetMapping("/count-by-storage/{storageId}")
    @RequiresPermissions("purchase:inbound:list")
    public Result<Integer> countByStorage(@PathVariable Long storageId) {
        return Result.success(inboundService.countByStorageId(storageId));
    }

    // ==================== 私有转换方法 ====================

    private InboundResponse convertToResponse(InboundDocument doc) {
        if (doc == null) return null;

        InboundResponse response = new InboundResponse();
        response.setInboundId(doc.getInboundId());
        response.setInboundNo(doc.getInboundNo());
        response.setInboundType(doc.getInboundType());
        response.setPoId(doc.getPoId());
        response.setStorageId(doc.getStorageId());
        response.setOperatorId(doc.getOperatorId());
        response.setInboundDate(doc.getInboundDate());
        response.setTotalQuantity(doc.getTotalQuantity());
        response.setStatus(doc.getStatus());
        response.setSyncStatus(doc.getSyncStatus());
        response.setRemark(doc.getRemark());
        response.setCreatedTime(doc.getCreatedTime());
        response.setUpdatedTime(doc.getUpdatedTime());

        // 转换明细
        if (doc.getDetails() != null) {
            List<InboundResponse.DetailVO> detailVOs = doc.getDetails().stream()
                    .map(this::convertToDetailVO)
                    .collect(Collectors.toList());
            response.setDetails(detailVOs);
        }

        return response;
    }

    private InboundResponse.DetailVO convertToDetailVO(InboundDetail detail) {
        if (detail == null) return null;

        InboundResponse.DetailVO vo = new InboundResponse.DetailVO();
        vo.setDetailId(detail.getDetailId());
        vo.setInboundId(detail.getInboundId());
        vo.setMaterialId(detail.getMaterialId());
        // 填充物料名称
        if (detail.getMaterialId() != null) {
            Material material = materialMapper.selectById(detail.getMaterialId());
            if (material != null) {
                vo.setMaterialCode(material.getMaterialCode());
                vo.setMaterialName(material.getMaterialName());
            }
        }
        vo.setLocationId(detail.getLocationId());
        vo.setBatchNo(detail.getBatchNo());
        vo.setQuantity(detail.getQuantity());
        vo.setUnitPrice(detail.getUnitPrice());
        vo.setTotalAmount(detail.getTotalAmount());
        vo.setQcResult(detail.getQcResult());
        vo.setSerialNos(detail.getSerialNos());
        vo.setCreatedTime(detail.getCreatedTime());
        return vo;
    }
}
