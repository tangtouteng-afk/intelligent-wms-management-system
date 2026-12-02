package com.wms.controller;

import com.wms.common.PageResult;
import com.wms.common.Result;
import com.wms.dto.ReceiveItem;
import com.wms.dto.PurchaseOrderCreateRequest;
import com.wms.dto.PurchaseOrderResponse;
import com.wms.entity.PurchaseOrder;
import com.wms.entity.PurchaseOrderDetail;
import com.wms.service.PurchaseOrderService;
import lombok.RequiredArgsConstructor;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.validation.Valid;

@RestController
@RequestMapping("/api/purchase-order")
@RequiredArgsConstructor
public class PurchaseOrderController {

    private final PurchaseOrderService purchaseOrderService;

    // ==================== 基础 CRUD ====================

    @PostMapping("/create")
    @RequiresPermissions("purchase:order:create")
    public Result<Long> create(@Valid @RequestBody PurchaseOrderCreateRequest request) {
        PurchaseOrder order = toOrder(request);
        List<PurchaseOrderDetail> details = toDetails(request);

        Long poId = purchaseOrderService.createOrder(order, details);
        return Result.success(poId);
    }

    @PutMapping("/update")
    @RequiresPermissions("purchase:order:update")
    public Result<Void> update(
        @Validated(PurchaseOrderCreateRequest.Update.class)
        @RequestBody PurchaseOrderCreateRequest request
    ) {
        PurchaseOrder order = toOrder(request);
        order.setPoId(request.getPoId());
        List<PurchaseOrderDetail> details = toDetails(request);

        purchaseOrderService.updateOrder(order, details);
        return Result.success();
    }

    @DeleteMapping("/delete/{poId}")
    @RequiresPermissions("purchase:order:delete")
    public Result<Void> delete(@PathVariable Long poId) {
        purchaseOrderService.deleteOrder(poId);
        return Result.success();
    }

    @GetMapping("/{poId}")
    @RequiresPermissions("purchase:order:list")
    public Result<PurchaseOrder> getById(@PathVariable Long poId) {
        return Result.success(purchaseOrderService.getById(poId));
    }

    @GetMapping("/page")
    @RequiresPermissions("purchase:order:list")
    public Result<PageResult<PurchaseOrder>> page(
            @RequestParam(defaultValue = "1") Integer pageNum,
            @RequestParam(defaultValue = "10") Integer pageSize,
            @RequestParam(required = false) String poNo,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) String status) {

        List<PurchaseOrder> list = purchaseOrderService.listPage(pageNum, pageSize, poNo, supplierId, status);
        int total = purchaseOrderService.count(poNo, supplierId, status);
        return Result.success(PageResult.of((long) total, list, pageNum, pageSize));
    }

    // ==================== 状态流转 ====================

    @PostMapping("/submit/{poId}")
    @RequiresPermissions("purchase:order:update")
    public Result<Void> submit(@PathVariable Long poId) {
        purchaseOrderService.submitOrder(poId);
        return Result.success();
    }

    @PostMapping("/approve/{poId}")
    @RequiresPermissions("purchase:order:approve")
    public Result<Void> approve(@PathVariable Long poId) {
        purchaseOrderService.approveOrder(poId);
        return Result.success();
    }

    @PostMapping("/reject/{poId}")
    @RequiresPermissions("purchase:order:approve")
    public Result<Void> reject(@PathVariable Long poId, @RequestParam(required = false) String reason) {
        purchaseOrderService.rejectOrder(poId, reason);
        return Result.success();
    }

    @PostMapping("/cancel/{poId}")
    @RequiresPermissions("purchase:order:update")
    public Result<Void> cancel(@PathVariable Long poId, @RequestParam(required = false) String reason) {
        purchaseOrderService.cancelOrder(poId, reason);
        return Result.success();
    }

    @PostMapping("/close/{poId}")
    @RequiresPermissions("purchase:order:approve")
    public Result<Void> close(@PathVariable Long poId) {
        purchaseOrderService.closeOrder(poId);
        return Result.success();
    }

    // ==================== 收货相关 ====================

    @PostMapping("/receive/{poId}")
    @RequiresPermissions("purchase:order:receive")
    public Result<Void> receive(@PathVariable Long poId, @RequestBody List<ReceiveItem> receiveItems) {
        purchaseOrderService.receiveOrder(poId, receiveItems);
        return Result.success();
    }

    @GetMapping("/all-received/{poId}")
    @RequiresPermissions("purchase:order:list")
    public Result<Boolean> allReceived(@PathVariable Long poId) {
        return Result.success(purchaseOrderService.isAllReceived(poId));
    }

    // ==================== 关联功能 ====================

    @PostMapping("/generate-inbound/{poId}")
    @RequiresPermissions("purchase:inbound:create")
    public Result<Long> generateInbound(@PathVariable Long poId,
                                        @RequestParam Long storageId) {
        Long inboundId = purchaseOrderService.generateInboundFromPo(poId, storageId, com.wms.util.ShiroUtils.getCurrentUserId());
        return Result.success(inboundId);
    }

    @GetMapping("/count-by-status")
    @RequiresPermissions("purchase:order:list")
    public Result<Map<String, Long>> countByStatus() {
        return Result.success(purchaseOrderService.countByStatus());
    }

    @GetMapping("/count-by-supplier/{supplierId}")
    @RequiresPermissions("purchase:order:list")
    public Result<Integer> countBySupplier(@PathVariable Long supplierId) {
        return Result.success(purchaseOrderService.countBySupplierId(supplierId));

    }
    @GetMapping("/detail/{poId}")
    @RequiresPermissions("purchase:order:list")
    public Result<PurchaseOrderResponse> detail(@PathVariable Long poId) {
        return Result.success(purchaseOrderService.getOrderDetailForView(poId));
    }

    private PurchaseOrder toOrder(PurchaseOrderCreateRequest request) {
        PurchaseOrder order = new PurchaseOrder();
        order.setSupplierId(request.getSupplierId());
        order.setErpPoNo(request.getErpPoNo());
        order.setOrderDate(request.getOrderDate());
        order.setExpectedDeliveryDate(request.getExpectedDeliveryDate());
        return order;
    }

    private List<PurchaseOrderDetail> toDetails(PurchaseOrderCreateRequest request) {
        List<PurchaseOrderDetail> details = new ArrayList<>();
        for (PurchaseOrderCreateRequest.DetailDTO dto : request.getDetailList()) {
            PurchaseOrderDetail detail = new PurchaseOrderDetail();
            detail.setMaterialId(dto.getMaterialId());
            detail.setQuantity(dto.getQuantity());
            detail.setUnitPrice(dto.getUnitPrice());
            detail.setExpectedDeliveryDate(dto.getExpectedDeliveryDate() != null
                ? dto.getExpectedDeliveryDate() : request.getExpectedDeliveryDate());
            details.add(detail);
        }
        return details;
    }
}
