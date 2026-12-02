package com.wms.service.impl;

import com.wms.common.exception.BusinessException;
import com.wms.dto.PurchaseOrderResponse;
import com.wms.dto.ReceiveItem;
import com.wms.entity.InboundDetail;
import com.wms.entity.InboundDocument;
import com.wms.entity.Location;
import com.wms.entity.Storage;
import com.wms.entity.PurchaseOrder;
import com.wms.entity.PurchaseOrderDetail;
import com.wms.enums.PurchaseOrderDetailStatusEnum;
import com.wms.enums.PurchaseOrderStatusEnum;
import com.wms.enums.SyncStatusEnum;
import com.wms.mapper.InboundDocumentMapper;
import com.wms.mapper.LocationMapper;
import com.wms.mapper.StorageMapper;
import com.wms.mapper.PurchaseOrderDetailMapper;
import com.wms.mapper.PurchaseOrderMapper;
import com.wms.service.InboundService;
import com.wms.service.PurchaseOrderService;
import com.wms.util.IdGenerator;
import com.wms.util.ShiroUtils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PurchaseOrderServiceImpl implements PurchaseOrderService {

    private final PurchaseOrderMapper purchaseOrderMapper;
    private final PurchaseOrderDetailMapper detailMapper;
    private final InboundDocumentMapper inboundDocumentMapper;
    private final InboundService inboundService;
    private final LocationMapper locationMapper;
    private final StorageMapper storageMapper;
    // ==================== 基础 CRUD ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createOrder(PurchaseOrder order, List<PurchaseOrderDetail> details) {
        validateOrder(order, details);

        Long currentUserId = ShiroUtils.getCurrentUserId();
        if (currentUserId == null) {
            throw new BusinessException("请先登录");
        }
        order.setCreatedBy(currentUserId);

        order.setPoNo(IdGenerator.generatePurchaseOrderNo());
        if (order.getErpPoNo() == null || order.getErpPoNo().trim().isEmpty()) {
            order.setErpPoNo(IdGenerator.generateErpPoNo());
        }
        order.setStatus(PurchaseOrderStatusEnum.CREATED.getCode());
        order.setSyncStatus(SyncStatusEnum.PENDING.getCode());
        if (order.getOrderDate() == null) {
            order.setOrderDate(LocalDate.now());
        }

        // 计算总金额
        order.setTotalAmount(calculateTotal(details));

        // ⬇️ 关键：先插入主订单，获取自增 poId
        purchaseOrderMapper.insert(order);
        log.debug("采购订单已插入: poId={}", order.getPoId());

        // ⬇️ 再保存明细
        for (PurchaseOrderDetail detail : details) {
            detail.setPoId(order.getPoId());  // 设置外键
            fillDetail(detail, order);
            detailMapper.insert(detail);
        }

        log.info("采购订单创建成功，订单号：{}，ID：{}", order.getPoNo(), order.getPoId());
        return order.getPoId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateOrder(PurchaseOrder order, List<PurchaseOrderDetail> details) {
        if (order == null || order.getPoId() == null) {
            throw new BusinessException("订单信息不能为空");
        }
        validateOrder(order, details);

        PurchaseOrder existOrder = purchaseOrderMapper.selectByIdForUpdate(order.getPoId());
        if (existOrder == null) {
            throw new BusinessException("采购订单不存在");
        }

        // 只有草稿状态才能修改
        if (!PurchaseOrderStatusEnum.CREATED.getCode().equals(existOrder.getStatus())) {
            throw new BusinessException("只有草稿状态的订单才能修改，当前状态：" + existOrder.getStatus());
        }

        // 更新订单头
        order.setPoNo(existOrder.getPoNo()); // 订单号不变
        order.setStatus(PurchaseOrderStatusEnum.CREATED.getCode());
        order.setSyncStatus(existOrder.getSyncStatus());
        if (order.getOrderDate() == null) {
            order.setOrderDate(existOrder.getOrderDate());
        }

        // 重新计算总金额（安全版）
        if (details != null && !details.isEmpty()) {
            order.setTotalAmount(calculateTotal(details));
        }

        purchaseOrderMapper.updateById(order);

        // 更新明细：先删除旧的，再插入新的
        if (details != null && !details.isEmpty()) {
            // 删除旧明细
            List<PurchaseOrderDetail> oldDetails = detailMapper.selectByPoId(order.getPoId());
            for (PurchaseOrderDetail old : oldDetails) {
                detailMapper.deleteById(old.getDetailId());
            }

            // 插入新明细
            for (PurchaseOrderDetail detail : details) {
                fillDetail(detail, order);
                detailMapper.insert(detail);
            }
        }

        log.info("采购订单修改成功，订单号：{}", order.getPoNo());
    }

@Override
@Transactional(rollbackFor = Exception.class)
public void deleteOrder(Long poId) {
    PurchaseOrder order = purchaseOrderMapper.selectByIdForUpdate(poId);
    if (order == null) {
        throw new BusinessException("采购订单不存在");
    }

    if (!PurchaseOrderStatusEnum.CREATED.getCode().equals(order.getStatus())) {
        throw new BusinessException("只有草稿状态的订单才能删除，当前状态：" + order.getStatus());
    }

    // 检查是否有关联的入库单（注入后可正常使用）
    List<InboundDocument> inboundDocs = inboundDocumentMapper.selectByPoId(poId);
    if (inboundDocs != null && !inboundDocs.isEmpty()) {
        throw new BusinessException("该订单已有入库单关联，无法删除");
    }

    List<PurchaseOrderDetail> details = detailMapper.selectByPoId(poId);
    for (PurchaseOrderDetail detail : details) {
        detailMapper.deleteById(detail.getDetailId());
    }

    int result = purchaseOrderMapper.deleteById(poId);
    if (result == 0) {
        throw new BusinessException("删除采购订单失败");
    }

    log.info("采购订单删除成功，订单号：{}", order.getPoNo());
}

    @Override
    public PurchaseOrder getOrderDetail(Long poId) {
        PurchaseOrder order = purchaseOrderMapper.selectById(poId);
        if (order == null) {
            throw new BusinessException("采购订单不存在");
        }
        List<PurchaseOrderDetail> details = detailMapper.selectByPoId(poId);
        order.setDetails(details);  // 需要在 PurchaseOrder 中添加 details 字段
        return order;
    }

    @Override
    public List<PurchaseOrder> listPage(Integer pageNum, Integer pageSize, String poNo, Long supplierId, String status) {
        int offset = (pageNum - 1) * pageSize;
        return purchaseOrderMapper.selectPage(offset, pageSize, poNo, supplierId, status);
    }

    @Override
    public int count(String poNo, Long supplierId, String status) {
        return purchaseOrderMapper.count(poNo, supplierId, status);
    }

    @Override
    public PurchaseOrder getById(Long poId) {
        return purchaseOrderMapper.selectById(poId);
    }

    // ==================== 状态流转 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitOrder(Long poId) {
        PurchaseOrder order = purchaseOrderMapper.selectByIdForUpdate(poId);
        if (order == null) {
            throw new BusinessException("采购订单不存在");
        }
        if (!PurchaseOrderStatusEnum.CREATED.getCode().equals(order.getStatus())) {
            throw new BusinessException("只有草稿状态的订单才能提交审核，当前状态：" + order.getStatus());
        }

        // 检查是否有明细
        List<PurchaseOrderDetail> details = detailMapper.selectByPoId(poId);
        if (details == null || details.isEmpty()) {
            throw new BusinessException("订单没有明细，无法提交");
        }

        order.setStatus(PurchaseOrderStatusEnum.SUBMITTED.getCode());
        purchaseOrderMapper.updateById(order);
        log.info("采购订单提交审核成功，订单号：{}", order.getPoNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void approveOrder(Long poId) {
        PurchaseOrder order = purchaseOrderMapper.selectByIdForUpdate(poId);
        if (order == null) {
            throw new BusinessException("采购订单不存在");
        }
        if (!PurchaseOrderStatusEnum.SUBMITTED.getCode().equals(order.getStatus())) {
            throw new BusinessException("只有已提交状态的订单才能审核通过，当前状态：" + order.getStatus());
        }
        order.setStatus(PurchaseOrderStatusEnum.APPROVED.getCode());
        purchaseOrderMapper.updateById(order);
        log.info("采购订单审核通过，订单号：{}", order.getPoNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void rejectOrder(Long poId, String reason) {
        PurchaseOrder order = purchaseOrderMapper.selectByIdForUpdate(poId);
        if (order == null) {
            throw new BusinessException("采购订单不存在");
        }
        if (!PurchaseOrderStatusEnum.SUBMITTED.getCode().equals(order.getStatus())) {
            throw new BusinessException("只有已提交状态的订单才能驳回，当前状态：" + order.getStatus());
        }
        order.setStatus(PurchaseOrderStatusEnum.CLOSED.getCode());
        purchaseOrderMapper.updateById(order);
        log.info("采购订单已驳回，订单号：{}，原因：{}", order.getPoNo(), reason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelOrder(Long poId, String reason) {
        PurchaseOrder order = purchaseOrderMapper.selectByIdForUpdate(poId);
        if (order == null) {
            throw new BusinessException("采购订单不存在");
        }

        String status = order.getStatus();
        if (!PurchaseOrderStatusEnum.SUBMITTED.getCode().equals(status)
                && !PurchaseOrderStatusEnum.APPROVED.getCode().equals(status)) {
            throw new BusinessException("只有已提交或已审核状态的订单才能取消，当前状态：" + status);
        }

        order.setStatus(PurchaseOrderStatusEnum.CLOSED.getCode());
        purchaseOrderMapper.updateById(order);
        log.info("采购订单已取消，订单号：{}，原因：{}", order.getPoNo(), reason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void closeOrder(Long poId) {
        PurchaseOrder order = purchaseOrderMapper.selectByIdForUpdate(poId);
        if (order == null) {
            throw new BusinessException("采购订单不存在");
        }
        if (!PurchaseOrderStatusEnum.RECEIVED.getCode().equals(order.getStatus())) {
            throw new BusinessException("只有已收货状态的订单才能关闭，当前状态：" + order.getStatus());
        }

        List<PurchaseOrderDetail> details = detailMapper.selectByPoId(poId);
        boolean allCompleted = details.stream().allMatch(d ->
                d.getReceivedQuantity().compareTo(d.getQuantity()) >= 0
        );

        if (!allCompleted) {
            throw new BusinessException("尚有明细未收齐，不能关闭订单");
        }

        order.setStatus(PurchaseOrderStatusEnum.CLOSED.getCode());
        purchaseOrderMapper.updateById(order);
        log.info("采购订单已关闭，订单号：{}", order.getPoNo());
    }

    // ==================== 收货相关 ====================

        @Override
        @Transactional(rollbackFor = Exception.class)
        public void receiveOrder(Long poId, List<ReceiveItem> receiveItems) {
            PurchaseOrder order = purchaseOrderMapper.selectByIdForUpdate(poId);
            if (order == null) {
                throw new BusinessException("采购订单不存在");
            }

            // 只有已审核或已部分收货的订单才能收货
            String status = order.getStatus();
            if (!PurchaseOrderStatusEnum.APPROVED.getCode().equals(status)
                    && !PurchaseOrderStatusEnum.RECEIVED.getCode().equals(status)) {
                throw new BusinessException("只有已审核或已收货状态的订单才能收货，当前状态：" + status);
            }

            if (receiveItems == null || receiveItems.isEmpty()) {
                throw new BusinessException("收货明细不能为空");
            }

            Map<Long, PurchaseOrderDetail> details = detailMapper.selectByPoIdForUpdate(poId).stream()
                    .collect(Collectors.toMap(PurchaseOrderDetail::getDetailId, detail -> detail));
            int validCount = 0;
            for (ReceiveItem item : receiveItems) {
                PurchaseOrderDetail detail = details.get(item.getDetailId());
                if (detail == null) {
                    throw new BusinessException("该订单不存在采购明细，ID：" + item.getDetailId());
                }

                if (detail.getReceivedQuantity() == null) {
                    detail.setReceivedQuantity(BigDecimal.ZERO);
                }
                BigDecimal receiveQty = item.getReceiveQuantity() != null ? item.getReceiveQuantity() : BigDecimal.ZERO;
                if (receiveQty.compareTo(BigDecimal.ZERO) < 0) {
                    throw new BusinessException("收货数量不能为负数，物料明细ID：" + item.getDetailId());
                }
                if (receiveQty.compareTo(BigDecimal.ZERO) == 0) {
                    log.warn("收货数量为0，跳过明细ID：{}", item.getDetailId());
                    continue;
                }

                // 计算已收 + 本次收货
                BigDecimal newReceived = detail.getReceivedQuantity().add(receiveQty);
                if (newReceived.compareTo(detail.getQuantity()) > 0) {
                    throw new BusinessException("收货数量不能超过采购数量，物料明细ID：" + item.getDetailId());
                }

                detail.setReceivedQuantity(newReceived);
                if (newReceived.compareTo(detail.getQuantity()) >= 0) {
                    detail.setStatus(PurchaseOrderDetailStatusEnum.COMPLETED.getCode());
                } else {
                    detail.setStatus(PurchaseOrderDetailStatusEnum.PARTIAL.getCode());
                }
                detailMapper.updateById(detail);
                validCount++;
            }

            if (validCount == 0) {
                throw new BusinessException("本次有效收货数量不能全部为0");
            }

            order.setStatus(PurchaseOrderStatusEnum.RECEIVED.getCode());
            purchaseOrderMapper.updateById(order);

            log.info("采购订单收货成功，订单号：{}，本次有效收货明细数：{}", order.getPoNo(), validCount);
        }

    @Override
    public boolean isAllReceived(Long poId) {
        List<PurchaseOrderDetail> details = detailMapper.selectByPoId(poId);
        return details.stream().allMatch(d ->
                d.getReceivedQuantity().compareTo(d.getQuantity()) >= 0
        );
    }

    // ==================== 关联功能 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long generateInboundFromPo(Long poId, Long storageId, Long operatorId) {
        PurchaseOrder order = purchaseOrderMapper.selectByIdForUpdate(poId);
        if (order == null) {
            throw new BusinessException("采购订单不存在");
        }
        if (!PurchaseOrderStatusEnum.APPROVED.getCode().equals(order.getStatus())
                && !PurchaseOrderStatusEnum.RECEIVED.getCode().equals(order.getStatus())) {
            throw new BusinessException("只有已审核或已收货的订单才能生成入库单");
        }
        if (storageId == null) {
            throw new BusinessException("目标仓库不能为空");
        }
        Storage storage = storageMapper.selectById(storageId);
        if (storage == null || !Integer.valueOf(1).equals(storage.getStatus())) {
            throw new BusinessException("目标仓库不存在或已停用");
        }

        List<Location> locations = locationMapper.selectByStorageId(storageId);
        if (locations != null) {
            locations = locations.stream().filter(location -> Integer.valueOf(1).equals(location.getStatus()))
                    .collect(Collectors.toList());
        }
        if (locations == null || locations.isEmpty()) {
            throw new BusinessException("目标仓库下没有可用库位，请先维护库位");
        }
        Long defaultLocationId = locations.get(0).getLocationId();

        List<PurchaseOrderDetail> allDetails = detailMapper.selectByPoId(poId);
        List<InboundDetail> inboundDetails = new ArrayList<>();
        for (PurchaseOrderDetail poDetail : allDetails) {
            BigDecimal ordered = poDetail.getQuantity() != null ? poDetail.getQuantity() : BigDecimal.ZERO;
            BigDecimal stored = poDetail.getInboundQuantity() != null ? poDetail.getInboundQuantity() : BigDecimal.ZERO;
            BigDecimal remaining = ordered.subtract(stored);
            if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            InboundDetail inDetail = new InboundDetail();
            inDetail.setPoDetailId(poDetail.getDetailId());
            inDetail.setMaterialId(poDetail.getMaterialId());
            inDetail.setLocationId(defaultLocationId);
            inDetail.setQuantity(remaining);
            inDetail.setUnitPrice(poDetail.getUnitPrice());
            inboundDetails.add(inDetail);
        }

        if (inboundDetails.isEmpty()) {
            throw new BusinessException("该订单所有明细已全部入库，无需再生成入库单");
        }

        InboundDocument document = new InboundDocument();
        document.setInboundType("PURCHASE");
        document.setPoId(poId);
        document.setStorageId(storageId);
        document.setOperatorId(operatorId != null ? operatorId : ShiroUtils.getCurrentUserId());
        document.setRemark("由采购订单 " + order.getPoNo() + " 自动生成");

        Long inboundId = inboundService.createInbound(document, inboundDetails);
        log.info("采购订单 {} 生成入库单成功，入库单ID：{}，明细数：{}", order.getPoNo(), inboundId, inboundDetails.size());
        return inboundId;
    }

    @Override
    public Map<String, Long> countByStatus() {
        List<PurchaseOrder> allOrders = purchaseOrderMapper.selectAll();
        return allOrders.stream()
                .collect(Collectors.groupingBy(PurchaseOrder::getStatus, Collectors.counting()));
    }

    @Override
    public int countBySupplierId(Long supplierId) {
        return purchaseOrderMapper.countBySupplierId(supplierId);
    }

    // ==================== 私有方法 ====================

    private void validateOrder(PurchaseOrder order, List<PurchaseOrderDetail> details) {
        if (order == null) {
            throw new BusinessException("采购订单信息不能为空");
        }
        if (details == null || details.isEmpty()) {
            throw new BusinessException("采购订单明细不能为空");
        }
        if (order.getSupplierId() == null) {
            throw new BusinessException("供应商不能为空");
        }
        for (PurchaseOrderDetail detail : details) {
            if (detail == null) {
                throw new BusinessException("采购明细项不能为空");
            }
            if (detail.getMaterialId() == null) {
                throw new BusinessException("物料ID不能为空");
            }
            if (detail.getQuantity() == null || detail.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("采购数量必须大于0");
            }
            if (detail.getUnitPrice() == null || detail.getUnitPrice().compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessException("采购单价不能小于0");
            }
        }
    }

    private void fillDetail(PurchaseOrderDetail detail, PurchaseOrder order) {
        detail.setPoId(order.getPoId());
        BigDecimal price = detail.getUnitPrice() != null ? detail.getUnitPrice() : BigDecimal.ZERO;
        BigDecimal qty = detail.getQuantity() != null ? detail.getQuantity() : BigDecimal.ZERO;
        detail.setAmount(price.multiply(qty));
        detail.setReceivedQuantity(BigDecimal.ZERO);
        detail.setStatus(PurchaseOrderDetailStatusEnum.PENDING.getCode());
        if (detail.getExpectedDeliveryDate() == null) {
            detail.setExpectedDeliveryDate(order.getExpectedDeliveryDate());
        }
    }
    @Override
    public PurchaseOrderResponse getOrderDetailForView(Long poId) {
        PurchaseOrderResponse resp = purchaseOrderMapper.selectByIdDto(poId);
        if (resp == null) {
            throw new BusinessException("采购订单不存在");
        }
        List<PurchaseOrderResponse.DetailVO> detailList = detailMapper.selectByPoIdWithMaterialName(poId);
        resp.setDetails(detailList);
        return resp;
    }

    private BigDecimal calculateTotal(List<PurchaseOrderDetail> details) {
        return details.stream().map(detail -> {
            BigDecimal price = detail.getUnitPrice() != null ? detail.getUnitPrice() : BigDecimal.ZERO;
            BigDecimal quantity = detail.getQuantity() != null ? detail.getQuantity() : BigDecimal.ZERO;
            return price.multiply(quantity);
        }).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
