package com.wms.service.pick;

import com.wms.common.exception.BusinessException;
import com.wms.dto.PickReturnRequest;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import com.wms.mapper.PickDetailMapper;
import com.wms.service.InventoryService;
import lombok.RequiredArgsConstructor;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Comparator;

/** 领料明细的锁库、实扣、释放和退料；所有写入参与调用方的业务事务。 */
@RequiredArgsConstructor
public final class PickStockOperations {
    private final PickDetailMapper detailMapper;
    private final InventoryService inventoryService;

    public BigDecimal reserveDetails(PickDocument document, List<PickDetail> details, Long operatorId) {
        BigDecimal totalQuantity = BigDecimal.ZERO;
        var lockOrder = details.stream()
                .sorted(Comparator.comparing(PickDetail::getMaterialId)
                        .thenComparing(PickDetail::getLocationId)
                        .thenComparing(PickDetail::getBatchNo))
                .toList();
        for (PickDetail detail : lockOrder) {
            inventoryService.lockStock(
                    detail.getMaterialId(),
                    detail.getLocationId(),
                    detail.getBatchNo(),
                    detail.getPlannedQuantity(),
                    operatorId,
                    "PICK",
                    document.getPickId()
            );

        }

        for (PickDetail detail : details) {
            detail.setPickId(document.getPickId());
            detail.setCheckStatus("PENDING");
            detail.setCreatedTime(LocalDateTime.now());
            detail.setUpdatedTime(LocalDateTime.now());
            detailMapper.insert(detail);

            totalQuantity = totalQuantity.add(detail.getPlannedQuantity());
        }

        return totalQuantity;
    }

    public void completeDetails(PickDocument document, List<PickDetail> details) {
        if (details != null) {
            for (PickDetail detail : details) {
                BigDecimal planned = detail.getPlannedQuantity() == null ? BigDecimal.ZERO : detail.getPlannedQuantity();
                if ("PASS".equals(detail.getCheckStatus())) {
                    if (detail.getActualQuantity() == null) {
                        throw new IllegalArgumentException("实际领料数量不能为空");
                    }
                    inventoryService.consumeLockedStock(
                            detail.getMaterialId(),
                            detail.getLocationId(),
                            detail.getBatchNo(),
                            planned,
                            detail.getActualQuantity(),
                            document.getOperatorId(),
                            "PICK",
                            document.getPickId()
                    );
                } else if ("FAIL".equals(detail.getCheckStatus())) {
                    if (planned.compareTo(BigDecimal.ZERO) > 0) {
                        inventoryService.unlockStock(
                                detail.getMaterialId(),
                                detail.getLocationId(),
                                detail.getBatchNo(),
                                planned,
                                document.getOperatorId(),
                                "PICK",
                                document.getPickId()
                        );
                    }
                } else {
                    throw new IllegalArgumentException("存在未完成校验的领料明细，无法完结领料单");
                }
            }
        }

    }

    public BigDecimal returnItems(PickDocument document, List<PickReturnRequest.PickReturnItem> items,
                                  Long operatorId, String cleanReason) {
        BigDecimal total = BigDecimal.ZERO;
        for (PickReturnRequest.PickReturnItem item : items) {
            total = total.add(returnItem(document, item, operatorId, cleanReason));
        }
        if (total.signum() == 0) throw new BusinessException("请至少输入一条大于0的退料数量");
        return total;
    }

    private BigDecimal returnItem(PickDocument document, PickReturnRequest.PickReturnItem item,
                                   Long operatorId, String cleanReason) {
        if (item == null || item.getDetailId() == null) {
            return BigDecimal.ZERO;
        }
        BigDecimal returnQty = item.getReturnQuantity() != null ? item.getReturnQuantity() : BigDecimal.ZERO;
        if (returnQty.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("退料数量不能为负数，明细ID：" + item.getDetailId());
        }
        if (returnQty.compareTo(BigDecimal.ZERO) == 0) {
            return BigDecimal.ZERO;
        }

        PickDetail detail = detailMapper.selectById(item.getDetailId());
        if (detail == null || !document.getPickId().equals(detail.getPickId())) {
            throw new BusinessException("领料明细不存在或不属于该领料单，明细ID：" + item.getDetailId());
        }
        if (!"PASS".equals(detail.getCheckStatus())) {
            throw new BusinessException("只有校验通过的实发明细才能退料，明细ID：" + item.getDetailId());
        }

        BigDecimal actual = detail.getActualQuantity() != null ? detail.getActualQuantity() : BigDecimal.ZERO;
        BigDecimal returned = detail.getReturnedQuantity() != null ? detail.getReturnedQuantity() : BigDecimal.ZERO;
        BigDecimal remain = actual.subtract(returned);
        if (returnQty.compareTo(remain) > 0) {
            throw new BusinessException("退料数量超过可退余额（可退：" + remain + "），明细ID：" + item.getDetailId());
        }

        inventoryService.inbound(
                detail.getMaterialId(),
                detail.getLocationId(),
                detail.getBatchNo(),
                returnQty,
                "PICK_RETURN",
                document.getPickId(),
                operatorId
        );

        detail.setReturnedQuantity(returned.add(returnQty));
        detailMapper.insertReturn(detail.getDetailId(), returnQty, operatorId, cleanReason);
        detailMapper.updateById(detail);

        return returnQty;
    }

    public void rollbackInventoryBeforeDelete(PickDocument document, List<PickDetail> details) {
        if (details == null || details.isEmpty()) {
            return;
        }

        String status = document.getStatus();
        if ("PICKING".equals(status) || "CHECKING".equals(status)) {
            for (PickDetail detail : details) {
                if (detail.getPlannedQuantity() != null
                        && detail.getPlannedQuantity().compareTo(BigDecimal.ZERO) > 0) {
                    inventoryService.unlockStock(
                            detail.getMaterialId(),
                            detail.getLocationId(),
                            detail.getBatchNo(),
                            detail.getPlannedQuantity(),
                            document.getOperatorId(),
                            "PICK",
                            document.getPickId()
                    );
                }
            }
        }
    }

    public void validatePickDetail(PickDetail detail) {
        if (detail == null) {
            throw new IllegalArgumentException("领料明细不能为空");
        }
        if (detail.getMaterialId() == null) {
            throw new IllegalArgumentException("物料ID不能为空");
        }
        if (detail.getLocationId() == null) {
            throw new IllegalArgumentException("库位ID不能为空");
        }
        if (detail.getBatchNo() == null || detail.getBatchNo().trim().isEmpty()) {
            throw new IllegalArgumentException("批次号不能为空");
        }
        if (detail.getPlannedQuantity() == null || detail.getPlannedQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("计划领料数量必须大于0");
        }
    }
}
