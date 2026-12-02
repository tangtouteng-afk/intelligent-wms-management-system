package com.wms.service.inbound;

import com.wms.common.exception.BusinessException;
import com.wms.entity.InboundDetail;
import com.wms.entity.InboundDocument;
import com.wms.entity.PurchaseOrder;
import com.wms.entity.PurchaseOrderDetail;
import com.wms.enums.PurchaseOrderDetailStatusEnum;
import com.wms.enums.PurchaseOrderStatusEnum;
import com.wms.mapper.PurchaseOrderDetailMapper;
import com.wms.mapper.PurchaseOrderMapper;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** 入库单与来源采购订单的剩余数量校验及上架回写（参与调用方事务）。 */
public final class InboundPurchaseOrderSupport {

    public void validatePoQuantities(InboundDocument document, List<InboundDetail> details,
                                     PurchaseOrderDetailMapper purchaseOrderDetailMapper) {
        if (document == null || document.getPoId() == null || details == null || details.isEmpty()
                || purchaseOrderDetailMapper == null) {
            return;
        }
        List<PurchaseOrderDetail> poDetails = purchaseOrderDetailMapper.selectByPoId(document.getPoId());
        if (poDetails == null || poDetails.isEmpty()) {
            throw new BusinessException("关联的采购订单无明细，PO ID：" + document.getPoId());
        }
        Map<Long, PurchaseOrderDetail> byId = poDetails.stream()
                .collect(Collectors.toMap(PurchaseOrderDetail::getDetailId, d -> d, (a, b) -> a));
        Map<Long, PurchaseOrderDetail> byMaterial = poDetails.stream()
                .collect(Collectors.toMap(PurchaseOrderDetail::getMaterialId, d -> d, (a, b) -> a));

        Map<Long, BigDecimal> requestQtyByPoDetail = new HashMap<>();
        for (InboundDetail detail : details) {
            PurchaseOrderDetail poDetail = detail.getPoDetailId() != null
                    ? byId.get(detail.getPoDetailId())
                    : byMaterial.get(detail.getMaterialId());
            if (poDetail == null) {
                throw new BusinessException("入库明细物料不属于关联采购订单，物料ID：" + detail.getMaterialId());
            }
            detail.setPoDetailId(poDetail.getDetailId());
            requestQtyByPoDetail.merge(poDetail.getDetailId(), detail.getQuantity(), BigDecimal::add);
        }

        for (Map.Entry<Long, BigDecimal> entry : requestQtyByPoDetail.entrySet()) {
            PurchaseOrderDetail poDetail = byId.get(entry.getKey());
            BigDecimal ordered = poDetail.getQuantity() != null ? poDetail.getQuantity() : BigDecimal.ZERO;
            BigDecimal stored = poDetail.getInboundQuantity() != null ? poDetail.getInboundQuantity() : BigDecimal.ZERO;
            BigDecimal remaining = ordered.subtract(stored);
            if (entry.getValue().compareTo(remaining) > 0) {
                throw new BusinessException("入库数量超过采购明细剩余可入库数量（剩余：" + remaining + "），采购明细ID：" + poDetail.getDetailId());
            }
        }
    }

    public void writeBackOnStored(InboundDocument document, List<InboundDetail> details,
                                  PurchaseOrderMapper purchaseOrderMapper,
                                  PurchaseOrderDetailMapper purchaseOrderDetailMapper) {
        if (document == null || document.getPoId() == null || details == null || details.isEmpty()
                || purchaseOrderDetailMapper == null) {
            return;
        }
        PurchaseOrder po = purchaseOrderMapper.selectByIdForUpdate(document.getPoId());
        if (po == null) {
            throw new BusinessException("关联采购订单不存在");
        }
        List<PurchaseOrderDetail> poDetails = purchaseOrderDetailMapper.selectByPoIdForUpdate(document.getPoId());
        if (poDetails == null || poDetails.isEmpty()) {
            throw new BusinessException("关联采购订单无明细，不能上架");
        }
        Map<Long, PurchaseOrderDetail> byId = poDetails.stream()
                .collect(Collectors.toMap(PurchaseOrderDetail::getDetailId, d -> d, (a, b) -> a));
        Map<Long, PurchaseOrderDetail> byMaterial = poDetails.stream()
                .collect(Collectors.toMap(PurchaseOrderDetail::getMaterialId, d -> d, (a, b) -> a));

        for (InboundDetail detail : details) {
            PurchaseOrderDetail poDetail = detail.getPoDetailId() != null
                    ? byId.get(detail.getPoDetailId())
                    : byMaterial.get(detail.getMaterialId());
            if (poDetail == null) {
                throw new BusinessException("入库明细不属于关联采购订单");
            }
            if (!Objects.equals(poDetail.getMaterialId(), detail.getMaterialId())) {
                throw new BusinessException("入库物料与来源采购明细不一致");
            }
            BigDecimal ordered = poDetail.getQuantity() != null ? poDetail.getQuantity() : BigDecimal.ZERO;
            BigDecimal oldInbound = poDetail.getInboundQuantity() != null ? poDetail.getInboundQuantity() : BigDecimal.ZERO;
            BigDecimal newInbound = oldInbound.add(detail.getQuantity());
            if (newInbound.compareTo(ordered) > 0) {
                throw new BusinessException("上架后累计入库数量超过采购订购数量，采购明细ID：" + poDetail.getDetailId());
            }
            poDetail.setInboundQuantity(newInbound);

            BigDecimal oldReceived = poDetail.getReceivedQuantity() != null ? poDetail.getReceivedQuantity() : BigDecimal.ZERO;
            if (oldReceived.compareTo(newInbound) < 0) {
                poDetail.setReceivedQuantity(newInbound);
            }
            if (newInbound.compareTo(ordered) >= 0) {
                poDetail.setStatus(PurchaseOrderDetailStatusEnum.COMPLETED.getCode());
            } else {
                poDetail.setStatus(PurchaseOrderDetailStatusEnum.PARTIAL.getCode());
            }
            purchaseOrderDetailMapper.updateById(poDetail);
        }

        if (PurchaseOrderStatusEnum.APPROVED.getCode().equals(po.getStatus())) {
            po.setStatus(PurchaseOrderStatusEnum.RECEIVED.getCode());
            purchaseOrderMapper.updateById(po);
        }
    }
}
