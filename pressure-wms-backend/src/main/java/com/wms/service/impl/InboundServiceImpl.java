package com.wms.service.impl;

import com.wms.common.exception.BusinessException;
import com.wms.dto.QcRequest;
import com.wms.entity.InboundDetail;
import com.wms.entity.InboundDocument;
import com.wms.entity.QcRecord;
import com.wms.enums.InboundStatusEnum;
import com.wms.enums.InboundTypeEnum;
import com.wms.enums.QcResultEnum;
import com.wms.enums.SyncStatusEnum;
import com.wms.mapper.InboundDetailMapper;
import com.wms.mapper.InboundDocumentMapper;
import com.wms.mapper.LocationMapper;
import com.wms.mapper.PurchaseOrderDetailMapper;
import com.wms.mapper.PurchaseOrderMapper;
import com.wms.mapper.QcRecordMapper;
import com.wms.service.InboundService;
import com.wms.service.InventoryService;
import com.wms.service.inbound.InboundPurchaseOrderSupport;
import com.wms.service.inbound.InboundQcSupport;
import com.wms.service.inbound.InboundValidator;
import com.wms.util.IdGenerator;
import com.wms.util.ShiroUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
public class InboundServiceImpl implements InboundService {

    private final InboundDocumentMapper inboundDocumentMapper;
    private final InboundDetailMapper inboundDetailMapper;
    private final QcRecordMapper qcRecordMapper;
    private final InventoryService inventoryService;
    private final InboundValidator validator;
    private final InboundQcSupport qcSupport;
    private final InboundPurchaseOrderSupport purchaseOrderSupport;

    @Autowired(required = false)
    private PurchaseOrderMapper purchaseOrderMapper;

    @Autowired(required = false)
    private PurchaseOrderDetailMapper purchaseOrderDetailMapper;

    @Autowired
    public InboundServiceImpl(InboundDocumentMapper inboundDocumentMapper,
                              InboundDetailMapper inboundDetailMapper,
                              QcRecordMapper qcRecordMapper,
                              InventoryService inventoryService,
                              LocationMapper locationMapper) {
        this.inboundDocumentMapper = inboundDocumentMapper;
        this.inboundDetailMapper = inboundDetailMapper;
        this.qcRecordMapper = qcRecordMapper;
        this.inventoryService = inventoryService;
        this.validator = new InboundValidator(inboundDetailMapper, locationMapper);
        this.qcSupport = new InboundQcSupport(inboundDocumentMapper, inboundDetailMapper, qcRecordMapper);
        this.purchaseOrderSupport = new InboundPurchaseOrderSupport();
    }

    // ==================== 基础 CRUD ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createInbound(InboundDocument document, List<InboundDetail> details) {
        if (document != null && document.getOperatorId() == null) {
            Long currentUserId = ShiroUtils.getCurrentUserId();
            if (currentUserId != null) {
                document.setOperatorId(currentUserId);
            }
        }
        validator.validateInbound(document, details);
        purchaseOrderSupport.validatePoQuantities(document, details, purchaseOrderDetailMapper);

        document.setInboundNo(IdGenerator.generateInboundNo());
        document.setStatus(InboundStatusEnum.DRAFT.getCode());
        document.setSyncStatus(SyncStatusEnum.PENDING.getCode());
        if (document.getInboundDate() == null) {
            document.setInboundDate(LocalDateTime.now());
        }

        BigDecimal totalQty = details.stream()
                .map(InboundDetail::getQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        document.setTotalQuantity(totalQty);

        inboundDocumentMapper.insert(document);

        saveDetails(document, details);

        log.info("入库单创建成功，入库单号：{}，ID：{}", document.getInboundNo(), document.getInboundId());
        return document.getInboundId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateInbound(InboundDocument document, List<InboundDetail> details) {
        if (document == null || document.getInboundId() == null) {
            throw new BusinessException("入库单信息不能为空");
        }

        InboundDocument existDoc = inboundDocumentMapper.selectByIdForUpdate(document.getInboundId());
        if (existDoc == null) {
            throw new BusinessException("入库单不存在");
        }

        if (!InboundStatusEnum.DRAFT.getCode().equals(existDoc.getStatus())) {
            throw new BusinessException("只有草稿状态的入库单才能修改，当前状态：" + existDoc.getStatus());
        }

        document.setInboundNo(existDoc.getInboundNo());
        document.setOperatorId(existDoc.getOperatorId());
        if (document.getStorageId() == null) document.setStorageId(existDoc.getStorageId());
        if (document.getInboundType() == null) document.setInboundType(existDoc.getInboundType());
        if ((details == null || details.isEmpty()) && (!document.getStorageId().equals(existDoc.getStorageId())
                || !document.getInboundType().equals(existDoc.getInboundType()))) {
            throw new BusinessException("更改入库类型或仓库时须同时提交明细");
        }
        document.setStatus(InboundStatusEnum.DRAFT.getCode());
        document.setSyncStatus(existDoc.getSyncStatus());

        if (details != null && !details.isEmpty()) {
            validator.validateInbound(document, details);
            purchaseOrderSupport.validatePoQuantities(document, details, purchaseOrderDetailMapper);
            BigDecimal totalQty = details.stream()
                    .map(InboundDetail::getQuantity)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            document.setTotalQuantity(totalQty);
        }

        inboundDocumentMapper.updateById(document);

        if (details != null && !details.isEmpty()) {
            List<InboundDetail> oldDetails = inboundDetailMapper.selectByInboundId(document.getInboundId());
            for (InboundDetail old : oldDetails) {
                inboundDetailMapper.deleteById(old.getDetailId());
            }

            saveDetails(document, details);
        }

        log.info("入库单修改成功，入库单号：{}", document.getInboundNo());
    }

    private void saveDetails(InboundDocument document, List<InboundDetail> details) {
        for (InboundDetail detail : details) {
            detail.setInboundId(document.getInboundId());
            detail.setQcResult(null);
            if (detail.getBatchNo() == null || detail.getBatchNo().trim().isEmpty()) {
                detail.setBatchNo(IdGenerator.generateRawBatchNo());
            } else {
                detail.setBatchNo(detail.getBatchNo().trim());
            }
            if (detail.getUnitPrice() != null && detail.getQuantity() != null) {
                detail.setTotalAmount(detail.getUnitPrice().multiply(detail.getQuantity()));
            }
            inboundDetailMapper.insert(detail);
            validator.reserveSerials(document, detail);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteInbound(Long inboundId) {
        InboundDocument document = inboundDocumentMapper.selectByIdForUpdate(inboundId);
        if (document == null) {
            throw new BusinessException("入库单不存在");
        }

        if (!InboundStatusEnum.DRAFT.getCode().equals(document.getStatus())) {
            throw new BusinessException("只有草稿状态的入库单才能删除，当前状态：" + document.getStatus());
        }

        List<InboundDetail> details = inboundDetailMapper.selectByInboundId(inboundId);
        if (details != null && !details.isEmpty()) {
            for (InboundDetail detail : details) {
                List<QcRecord> qcRecords = qcRecordMapper.selectByInboundDetailId(detail.getDetailId());
                if (qcRecords != null && !qcRecords.isEmpty()) {
                    throw new BusinessException("该入库单已有质检记录，无法删除，明细ID：" + detail.getDetailId());
                }
            }
            for (InboundDetail detail : details) {
                inboundDetailMapper.deleteById(detail.getDetailId());
            }
        }

        int result = inboundDocumentMapper.deleteById(inboundId);
        if (result == 0) {
            throw new BusinessException("删除入库单失败");
        }

        log.info("入库单删除成功，入库单号：{}", document.getInboundNo());
    }

    // ==================== 作废/撤销 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelInbound(Long inboundId, String reason) {
        InboundDocument document = inboundDocumentMapper.selectByIdForUpdate(inboundId);
        if (document == null) {
            throw new BusinessException("入库单不存在");
        }

        String status = document.getStatus();
        if (!InboundStatusEnum.DRAFT.getCode().equals(status)
                && !InboundStatusEnum.QC_PENDING.getCode().equals(status)
                && !InboundStatusEnum.QC_REJECT.getCode().equals(status)) {
            throw new BusinessException("只有草稿或待检验状态的入库单才能作废，当前状态：" + status);
        }

        if (InboundStatusEnum.CANCELLED.getCode().equals(status)) {
            throw new BusinessException("该入库单已作废");
        }

        document.setStatus(InboundStatusEnum.CANCELLED.getCode());
        inboundDetailMapper.releaseProducts(inboundId);

        if (reason != null && !reason.isEmpty()) {
            String oldRemark = document.getRemark();
            String cancelRemark = "【作废】" + reason;
            if (oldRemark != null && !oldRemark.isEmpty()) {
                document.setRemark(oldRemark + "；" + cancelRemark);
            } else {
                document.setRemark(cancelRemark);
            }
        }

        inboundDocumentMapper.updateById(document);

        log.info("入库单作废成功，入库单号：{}，原因：{}", document.getInboundNo(), reason);
    }

    @Override
    public InboundDocument getInboundDetail(Long inboundId) {
        InboundDocument document = inboundDocumentMapper.selectById(inboundId);
        if (document == null) {
            throw new BusinessException("入库单不存在");
        }
        List<InboundDetail> details = inboundDetailMapper.selectByInboundId(inboundId);
        if (InboundTypeEnum.PRODUCTION.getCode().equals(document.getInboundType())) {
            details.forEach(d -> d.setSerialNos(inboundDetailMapper.selectSerialNos(d.getDetailId())));
        }
        document.setDetails(details);
        return document;
    }

    @Override
    public List<InboundDocument> listPage(Integer pageNum, Integer pageSize,
                                          String inboundNo, String status,
                                          String inboundType, Long storageId) {
        int offset = (pageNum - 1) * pageSize;
        return inboundDocumentMapper.selectPage(offset, pageSize, inboundNo, status, inboundType, storageId);
    }

    @Override
    public int count(String inboundNo, String status, String inboundType, Long storageId) {
        return inboundDocumentMapper.count(inboundNo, status, inboundType, storageId);
    }

    // ==================== 质检相关 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void submitQc(Long inboundId) {
        qcSupport.submitQc(inboundId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void executeQc(Long inboundId, List<QcRequest> qcResults) {
        qcSupport.executeQc(inboundId, qcResults);
    }

    @Override
    public boolean isAllQcPassed(Long inboundId) {
        return qcSupport.isAllQcPassed(inboundId);
    }

    // ==================== 入库上架 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void storeInbound(Long inboundId, Long operatorId) {
        InboundDocument document = inboundDocumentMapper.selectByIdForUpdate(inboundId);
        if (document == null) {
            throw new BusinessException("入库单不存在");
        }

        if (!InboundStatusEnum.QC_PASS.getCode().equals(document.getStatus())) {
            throw new BusinessException("只有质检通过的入库单才能入库上架，当前状态：" + document.getStatus());
        }

        List<InboundDetail> details = inboundDetailMapper.selectByInboundId(inboundId);

        if (details.stream().anyMatch(d -> !QcResultEnum.PASS.getCode().equals(d.getQcResult()))) {
            throw new BusinessException("存在未通过质检的物料，不能入库");
        }
        postInventory(document, details, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void directStore(Long inboundId, Long operatorId) {
        InboundDocument document = inboundDocumentMapper.selectByIdForUpdate(inboundId);
        if (document == null) {
            throw new BusinessException("入库单不存在");
        }

        if (!InboundStatusEnum.DRAFT.getCode().equals(document.getStatus())) {
            throw new BusinessException("只有草稿状态的入库单才能直接入库，当前状态：" + document.getStatus());
        }

        List<InboundDetail> details = inboundDetailMapper.selectByInboundId(inboundId);
        postInventory(document, details, operatorId);

        log.info("直接入库成功，入库单号：{}", document.getInboundNo());
    }

    private void postInventory(InboundDocument document, List<InboundDetail> details, Long operatorId) {
        Long inboundId = document.getInboundId();
        if (details == null || details.isEmpty()) {
            throw new BusinessException("入库单没有明细，不能上架");
        }
        // Lock source quantities before stock rows. All writes roll back together on failure.
        purchaseOrderSupport.writeBackOnStored(document, details, purchaseOrderMapper, purchaseOrderDetailMapper);

        for (InboundDetail detail : details) {
            if (InboundTypeEnum.PRODUCTION.getCode().equals(document.getInboundType())) {
                int stored = inboundDetailMapper.storeProducts(detail.getDetailId());
                if (stored > 0 || inboundDetailMapper.countBatchProducts(detail.getMaterialId(), detail.getBatchNo()) > 0) {
                    if (BigDecimal.valueOf(stored).compareTo(detail.getQuantity()) != 0) {
                        throw new BusinessException("本批成品的可入库序列号数量与单据不一致，请核对成品质检和关联明细");
                    }
                }
            }
            inventoryService.inbound(
                    detail.getMaterialId(),
                    detail.getLocationId(),
                    detail.getBatchNo(),
                    detail.getQuantity(),
                    "INBOUND",
                    inboundId,
                    operatorId != null ? operatorId : document.getOperatorId()
            );
        }

        document.setStatus(InboundStatusEnum.STORED.getCode());
        document.setSyncStatus(SyncStatusEnum.PENDING.getCode());
        inboundDocumentMapper.updateById(document);

        log.info("入库上架成功，入库单号：{}，操作人ID：{}", document.getInboundNo(), operatorId);
    }

    // ==================== 关联功能 ====================

    @Override
    public List<InboundDocument> getByPoId(Long poId) {
        return inboundDocumentMapper.selectByPoId(poId);
    }

    @Override
    public Map<String, Long> countByStatus() {
        List<InboundDocument> allDocs = inboundDocumentMapper.selectAll();
        return allDocs.stream()
                .collect(Collectors.groupingBy(InboundDocument::getStatus, Collectors.counting()));
    }

    @Override
    public int countByStorageId(Long storageId) {
        return inboundDocumentMapper.countByStorageId(storageId);
    }
}
