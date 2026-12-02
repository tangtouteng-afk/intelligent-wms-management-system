package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.OutboundItemRequest;
import com.wms.dto.OutboundRequest;
import com.wms.dto.OutboundResponse;
import com.wms.entity.OutboundDetail;
import com.wms.entity.OutboundDocument;
import com.wms.mapper.FinishProductMapper;
import com.wms.mapper.InboundDetailMapper;
import com.wms.mapper.OutboundDetailMapper;
import com.wms.mapper.OutboundDetailProductMapper;
import com.wms.mapper.OutboundDocumentMapper;
import com.wms.mapper.PickDetailMapper;
import com.wms.mapper.PickDocumentMapper;
import com.wms.service.BasicDataCacheService;
import com.wms.service.InventoryService;
import com.wms.service.OutboundService;
import com.wms.service.TraceService;
import com.wms.service.outbound.OutboundProductBinder;
import com.wms.service.outbound.OutboundQuerySupport;
import com.wms.service.outbound.OutboundValidator;
import com.wms.util.IdGenerator;
import com.wms.util.ShiroUtils;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Log4j2
@Service
public class OutboundServiceImpl implements OutboundService {

    private final OutboundDocumentMapper outboundDocumentMapper;
    private final OutboundDetailMapper outboundDetailMapper;
    private final InventoryService inventoryService;
    private final OutboundQuerySupport queries;
    private final OutboundValidator validator;
    private final OutboundProductBinder productBinder;

    @Autowired(required = false)
    private TraceService traceService;

    @Autowired(required = false)
    private OutboundDetailProductMapper outboundDetailProductMapper;

    @Autowired(required = false)
    private FinishProductMapper finishProductMapper;

    @Autowired
    private PickDetailMapper pickDetailMapper;

    @Autowired
    private InboundDetailMapper inboundDetailMapper;

    @Autowired
    public OutboundServiceImpl(OutboundDocumentMapper outboundDocumentMapper,
                               OutboundDetailMapper outboundDetailMapper,
                               PickDocumentMapper pickDocumentMapper,
                               InventoryService inventoryService,
                               BasicDataCacheService basicDataCacheService) {
        this.outboundDocumentMapper = outboundDocumentMapper;
        this.outboundDetailMapper = outboundDetailMapper;
        this.inventoryService = inventoryService;
        this.queries = new OutboundQuerySupport(outboundDocumentMapper, outboundDetailMapper, basicDataCacheService);
        this.validator = new OutboundValidator(outboundDocumentMapper, pickDocumentMapper, basicDataCacheService);
        this.productBinder = new OutboundProductBinder();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OutboundResponse create(OutboundRequest request) {
        log.info("创建出库单");

        validator.validateSourceType(request);
        BigDecimal totalQuantity = validator.validateDetails(request);

        OutboundDocument document = new OutboundDocument();
        BeanUtils.copyProperties(request, document);
        if (document.getOperatorId() == null) {
            document.setOperatorId(resolveOperatorId());
        }
        if (document.getOutboundType() == null || document.getOutboundType().trim().isEmpty()) {
            document.setOutboundType("SALE");
        }
        if ("SALE".equals(document.getOutboundType())
                && (document.getSalesOrderNo() == null || document.getSalesOrderNo().trim().isEmpty())) {
            document.setSalesOrderNo(IdGenerator.generateSalesOrderNo());
        }
        document.setOutboundNo(IdGenerator.generateOutboundNo());
        document.setOutboundDate(LocalDateTime.now());
        document.setStatus("DRAFT");
        document.setSyncStatus("PENDING");
        document.setTotalQuantity(totalQuantity);

        outboundDocumentMapper.insert(document);
        insertDetails(document, request.getDetails());

        return getById(document.getOutboundId());
    }

    @Override
    public OutboundResponse getById(Long id) {
        return queries.getById(id, outboundDetailProductMapper);
    }

    @Override
    public PageResult<OutboundResponse> page(Integer pageNum, Integer pageSize, String keyword, String outboundType) {
        return queries.page(pageNum, pageSize, keyword, outboundType);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean confirm(Long id) {
        OutboundDocument document = outboundDocumentMapper.selectByIdForUpdate(id);
        if (document == null) {
            throw new BusinessException("出库单不存在");
        }
        if (!"DRAFT".equals(document.getStatus())) {
            throw new BusinessException("出库单状态不允许确认");
        }

        List<OutboundDetail> details = outboundDetailMapper.selectByOutboundId(id);
        if (details == null || details.isEmpty()) {
            throw new BusinessException("出库单无明细记录，无法确认出库");
        }

        int rows = outboundDocumentMapper.updateStatusCas(id, "DRAFT", "COMPLETED");
        if (rows == 0) {
            throw new BusinessException("出库单状态已变更，请勿重复确认");
        }

        boolean deductedByPick = validator.validateIssuedPick(document, details, pickDetailMapper, outboundDetailProductMapper);
        productBinder.validateBoundProductLocations(details, outboundDetailProductMapper, finishProductMapper, inboundDetailMapper);

        if (!deductedByPick) {
            Long operatorId = document.getOperatorId() != null ? document.getOperatorId() : resolveOperatorId();
            for (OutboundDetail detail : details) {
                inventoryService.outbound(
                        detail.getMaterialId(),
                        detail.getLocationId(),
                        detail.getBatchNo(),
                        detail.getQuantity(),
                        "OUTBOUND",
                        id,
                        operatorId
                );
            }
        }

        if (traceService != null) {
            traceService.syncOnOutboundConfirmed(document, details);
        }

        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean cancel(Long id) {
        OutboundDocument document = outboundDocumentMapper.selectByIdForUpdate(id);
        if (document == null) {
            throw new BusinessException("出库单不存在");
        }
        if ("COMPLETED".equals(document.getStatus())) {
            throw new BusinessException("已完成的出库单不能取消");
        }
        if ("CANCELLED".equals(document.getStatus())) {
            return true;
        }
        int rows = outboundDocumentMapper.updateStatusCas(id, document.getStatus(), "CANCELLED");
        if (rows == 0) {
            throw new BusinessException("出库单状态已变更，请刷新后重试");
        }
        if (outboundDetailProductMapper != null) {
            outboundDetailProductMapper.deleteByOutboundId(id);
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean delete(Long id) {
        OutboundDocument document = outboundDocumentMapper.selectByIdForUpdate(id);
        if (document == null) {
            throw new BusinessException("出库单不存在");
        }
        if (!"DRAFT".equals(document.getStatus()) && !"CANCELLED".equals(document.getStatus())) {
            throw new BusinessException("只有草稿或已取消的出库单可以删除");
        }
        if (outboundDetailProductMapper != null) {
            outboundDetailProductMapper.deleteByOutboundId(id);
        }
        outboundDetailMapper.deleteByOutboundId(id);
        int rows = outboundDocumentMapper.deleteById(id);
        return rows > 0;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean deleteBatch(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的出库单");
        }
        for (Long id : ids) {
            delete(id);
        }
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean update(OutboundRequest request) {
        log.info("更新出库单，ID：{}", request.getOutboundId());

        if (request.getOutboundId() == null) {
            throw new BusinessException("出库单ID不能为空");
        }

        OutboundDocument exist = outboundDocumentMapper.selectByIdForUpdate(request.getOutboundId());
        if (exist == null) {
            throw new BusinessException("出库单不存在");
        }

        if (!"DRAFT".equals(exist.getStatus())) {
            throw new BusinessException("只有草稿状态的出库单可以修改");
        }

        validator.validateSourceType(request);
        BigDecimal total = validator.validateDetails(request);
        if (outboundDetailProductMapper != null) outboundDetailProductMapper.deleteByOutboundId(exist.getOutboundId());
        outboundDetailMapper.deleteByOutboundId(exist.getOutboundId());

        OutboundDocument document = new OutboundDocument();
        BeanUtils.copyProperties(request, document);
        document.setOutboundId(exist.getOutboundId());
        document.setOutboundNo(exist.getOutboundNo());
        document.setOperatorId(exist.getOperatorId());
        document.setOutboundDate(exist.getOutboundDate());
        document.setStatus("DRAFT");
        document.setSyncStatus(exist.getSyncStatus());
        document.setTotalQuantity(total);
        outboundDocumentMapper.updateById(document);
        insertDetails(document, request.getDetails());
        return true;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateStatus(Long id, String status) {
        log.info("修改出库状态，ID：{}，状态：{}", id, status);
        if ("COMPLETED".equals(status)) {
            return confirm(id);
        }
        if ("CANCELLED".equals(status)) {
            return cancel(id);
        }

        OutboundDocument exist = outboundDocumentMapper.selectById(id);
        if (exist == null) {
            throw new BusinessException("出库单不存在");
        }

        if (status != null && status.equals(exist.getStatus())) return true;
        throw new BusinessException("出库单仅支持从草稿确认出库或取消");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public boolean updateSyncStatus(Long id, String syncStatus) {
        log.info("修改同步状态，ID：{}，同步状态：{}", id, syncStatus);

        OutboundDocument exist = outboundDocumentMapper.selectById(id);
        if (exist == null) {
            throw new BusinessException("出库单不存在");
        }

        return outboundDocumentMapper.updateSyncStatus(id, syncStatus) > 0;
    }

    private void insertDetails(OutboundDocument document, List<OutboundItemRequest> items) {
        for (OutboundItemRequest itemReq : items) {
            OutboundDetail detail = new OutboundDetail();
            BeanUtils.copyProperties(itemReq, detail);
            detail.setOutboundId(document.getOutboundId());
            if (detail.getUnitPrice() != null && detail.getQuantity() != null) {
                detail.setTotalAmount(detail.getUnitPrice().multiply(detail.getQuantity()));
            }
            outboundDetailMapper.insert(detail);
            productBinder.bindOutboundProducts(
                    document.getOutboundId(),
                    detail,
                    itemReq.getProductIds(),
                    outboundDetailProductMapper,
                    finishProductMapper,
                    inboundDetailMapper
            );
        }
    }

    private static Long resolveOperatorId() {
        try {
            Long uid = ShiroUtils.getCurrentUserId();
            return uid != null ? uid : 1L;
        } catch (Exception e) {
            return 1L;
        }
    }
}
