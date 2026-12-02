package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.BatchRelationshipRequest;
import com.wms.dto.TraceRequest;
import com.wms.dto.TraceResponse;
import com.wms.entity.BatchRelationship;
import com.wms.entity.FinishProduct;
import com.wms.entity.InboundDetail;
import com.wms.entity.OutboundDetail;
import com.wms.entity.OutboundDocument;
import com.wms.entity.PickApplication;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import com.wms.entity.TraceabilityChain;
import com.wms.mapper.BatchRelationshipMapper;
import com.wms.mapper.FinishProductMapper;
import com.wms.mapper.InboundDetailMapper;
import com.wms.mapper.PickApplicationMapper;
import com.wms.mapper.PickDetailMapper;
import com.wms.mapper.PickDocumentMapper;
import com.wms.mapper.SupplierMapper;
import com.wms.mapper.TraceabilityChainMapper;
import com.wms.service.BasicDataCacheService;
import com.wms.service.TraceService;
import com.wms.service.trace.TraceChainEnricher;
import com.wms.service.trace.TraceResponseAssembler;
import static com.wms.service.trace.TraceValues.*;
import com.wms.util.IdGenerator;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 追溯管理 Service 实现类：
 * <ul>
 *   <li>修复创建追溯记录丢弃上下游字段的 Bug，支持按 productId 幂等创建/更新；</li>
 *   <li>打通「成品登记 → 成品质检 → 销售出库确认 → 批次关系新增」全流程写时自动织网；</li>
 *   <li>提供查时动态反查补全引擎（TraceChainEnricher），对存量缺失单号自动顺藤摸瓜反查补齐。</li>
 * </ul>
 */
@Log4j2
@Service
public class TraceServiceImpl implements TraceService {

    private final TraceabilityChainMapper traceabilityChainMapper;
    private final BatchRelationshipMapper batchRelationshipMapper;
    private final FinishProductMapper finishProductMapper;
    private final TraceResponseAssembler responses;
    private final TraceChainEnricher enricher;

    @Autowired(required = false)
    private InboundDetailMapper inboundDetailMapper;

    @Autowired(required = false)
    private com.wms.mapper.OutboundDetailProductMapper outboundDetailProductMapper;

    @Autowired(required = false)
    private PickDetailMapper pickDetailMapper;

    @Autowired(required = false)
    private PickDocumentMapper pickDocumentMapper;

    @Autowired(required = false)
    private PickApplicationMapper pickApplicationMapper;

    @Autowired
    public TraceServiceImpl(TraceabilityChainMapper traceabilityChainMapper,
                            BatchRelationshipMapper batchRelationshipMapper,
                            FinishProductMapper finishProductMapper,
                            SupplierMapper supplierMapper,
                            BasicDataCacheService basicDataCacheService,
                            TraceChainEnricher enricher) {
        this.traceabilityChainMapper = traceabilityChainMapper;
        this.batchRelationshipMapper = batchRelationshipMapper;
        this.finishProductMapper = finishProductMapper;
        this.responses = new TraceResponseAssembler(finishProductMapper, supplierMapper,
                basicDataCacheService, batchRelationshipMapper, enricher);
        this.enricher = enricher;
    }

    // ==================== 追溯记录 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void createTrace(TraceRequest request) {
        if (request == null || request.getProductId() == null) {
            throw new BusinessException("请选择关联成品");
        }
        log.info("创建或更新追溯记录，成品ID={}", request.getProductId());

        FinishProduct product = finishProductMapper.selectById(request.getProductId());
        if (product == null) {
            throw new BusinessException("成品不存在，ID=" + request.getProductId());
        }

        TraceabilityChain chain = traceabilityChainMapper.selectByProductId(request.getProductId());
        boolean isNew = (chain == null);
        if (isNew) {
            chain = new TraceabilityChain();
            chain.setProductId(request.getProductId());
            chain.setTraceNo(notBlank(request.getTraceNo())
                    ? trimMax(request.getTraceNo(), 30) : IdGenerator.generateTraceNo());
        }

        // 复制用户显式传入的非空字段（修复原先只保存3个字段的 Bug）
        if (notBlank(request.getBatchNo())) {
            chain.setBatchNo(trimMax(request.getBatchNo(), 30));
        }
        if (notBlank(request.getRawMaterialBatch())) {
            chain.setRawMaterialBatch(trimMax(request.getRawMaterialBatch(), 30));
        }
        if (request.getSupplierId() != null) {
            chain.setSupplierId(request.getSupplierId());
        }
        if (notBlank(request.getInboundDocNo())) {
            chain.setInboundDocNo(trimMax(request.getInboundDocNo(), 30));
        }
        if (notBlank(request.getPickDocNo())) {
            chain.setPickDocNo(trimMax(request.getPickDocNo(), 30));
        }
        if (notBlank(request.getWorkOrderNo())) {
            chain.setWorkOrderNo(trimMax(request.getWorkOrderNo(), 30));
        }
        if (notBlank(request.getQcRecordNo())) {
            chain.setQcRecordNo(trimMax(request.getQcRecordNo(), 30));
        }
        if (notBlank(request.getOutboundDocNo())) {
            chain.setOutboundDocNo(trimMax(request.getOutboundDocNo(), 30));
        }
        if (notBlank(request.getCustomerName())) {
            chain.setCustomerName(trimMax(request.getCustomerName(), 100));
        }
        if (notBlank(request.getTraceData())) {
            chain.setTraceData(request.getTraceData().trim());
        }

        // 对留空字段执行自动上下游推导补全
        enricher.enrich(chain, product);

        if (isNew) {
            traceabilityChainMapper.insert(chain);
        } else {
            traceabilityChainMapper.updateById(chain);
        }
    }

    @Override
    public TraceResponse getByTraceNo(String traceNo) {
        TraceabilityChain chain = traceabilityChainMapper.selectByTraceNo(traceNo);
        if (chain == null) {
            throw new BusinessException("追溯记录不存在");
        }
        return responses.convertSingleToResponse(chain);
    }

    @Override
    public TraceResponse getByProductId(Long productId) {
        TraceabilityChain chain = traceabilityChainMapper.selectByProductId(productId);
        if (chain == null) {
            throw new BusinessException("追溯记录不存在");
        }
        return responses.convertSingleToResponse(chain);
    }

    @Override
    public PageResult<TraceResponse> listTraces(TraceRequest request) {
        int safePage = request == null ? 1 : request.resolvePageNum();
        int safeSize = request == null ? 10 : request.resolvePageSize();
        int offset = (safePage - 1) * safeSize;

        TraceabilityChain condition = new TraceabilityChain();
        if (request != null) {
            condition.setTraceNo(request.getTraceNo());
            condition.setProductId(request.getProductId());
            condition.setBatchNo(request.getBatchNo());
            condition.setWorkOrderNo(request.getWorkOrderNo());
        }

        List<TraceabilityChain> list = traceabilityChainMapper.selectPage(offset, safeSize, condition);
        Long total = traceabilityChainMapper.count(condition);

        return PageResult.of(total == null ? 0L : total, responses.convertBatchToResponses(list), safePage, safeSize);
    }

    @Override
    public List<TraceResponse> getByBatchNo(String batchNo) {
        return responses.convertBatchToResponses(traceabilityChainMapper.selectByBatchNo(batchNo));
    }

    @Override
    public List<TraceResponse> getByWorkOrderNo(String workOrderNo) {
        return responses.convertBatchToResponses(traceabilityChainMapper.selectByWorkOrderNo(workOrderNo));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public TraceResponse getFullTraceByProductId(Long productId) {
        log.info("完整追溯，成品ID={}", productId);

        FinishProduct product = finishProductMapper.selectById(productId);
        if (product == null) {
            throw new BusinessException("成品不存在");
        }

        TraceabilityChain chain = traceabilityChainMapper.selectByProductId(productId);
        boolean isNew = (chain == null);
        if (isNew) {
            chain = new TraceabilityChain();
            chain.setProductId(productId);
            chain.setBatchNo(product.getProductionBatchNo());
            chain.setTraceNo(IdGenerator.generateTraceNo());
        }

        boolean enriched = enricher.enrich(chain, product);
        if (isNew) {
            traceabilityChainMapper.insert(chain);
        } else if (enriched) {
            traceabilityChainMapper.updateById(chain);
        }

        return responses.buildFullResponse(chain, product);
    }

    @Override
    public TraceResponse previewAutoTraceByProductId(Long productId) {
        FinishProduct product = finishProductMapper.selectById(productId);
        if (product == null) {
            throw new BusinessException("成品不存在");
        }
        TraceabilityChain existing = traceabilityChainMapper.selectByProductId(productId);
        TraceabilityChain preview = new TraceabilityChain();
        if (existing != null) {
            BeanUtils.copyProperties(existing, preview);
        } else {
            preview.setProductId(productId);
            preview.setTraceNo(IdGenerator.generateTraceNo());
            preview.setBatchNo(product.getProductionBatchNo());
        }
        enricher.enrich(preview, product);
        return responses.buildFullResponse(preview, product);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteTrace(Long traceId) {
        log.info("删除追溯记录，ID={}", traceId);
        if (traceId == null) {
            throw new BusinessException("追溯记录ID不能为空");
        }
        TraceabilityChain existing = traceabilityChainMapper.selectById(traceId);
        if (existing == null) {
            throw new BusinessException("追溯记录不存在");
        }
        traceabilityChainMapper.deleteById(traceId);
    }

    // ==================== 业务事件自动织网钩子 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncOnProductCreated(FinishProduct product, Long pickId, String workOrderNo) {
        if (product == null || product.getProductId() == null) {
            return;
        }
        String prodBatch = product.getProductionBatchNo();
        PickDocument pickDoc = null;
        PickApplication pickApp = null;

        if (pickId != null && pickDocumentMapper != null) {
            pickDoc = pickDocumentMapper.selectById(pickId);
            if (pickDoc != null && pickDoc.getApplicationId() != null && pickApplicationMapper != null) {
                pickApp = pickApplicationMapper.selectById(pickDoc.getApplicationId());
            }
            if (pickDoc != null && notBlank(prodBatch) && pickDetailMapper != null) {
                List<PickDetail> pickDetails = pickDetailMapper.selectByPickId(pickId);
                List<BatchRelationship> existingRels = batchRelationshipMapper.selectByParentBatchNo(prodBatch);
                Set<String> existingChildBatches = existingRels == null ? Collections.emptySet()
                        : existingRels.stream().map(BatchRelationship::getChildBatchNo).filter(Objects::nonNull).collect(Collectors.toSet());
                if (pickDetails != null) {
                    for (PickDetail pd : pickDetails) {
                        if (notBlank(pd.getBatchNo()) && pd.getMaterialId() != null
                                && !existingChildBatches.contains(pd.getBatchNo())) {
                            BatchRelationship rel = new BatchRelationship();
                            rel.setParentBatchNo(trimMax(prodBatch, 30));
                            rel.setChildBatchNo(trimMax(pd.getBatchNo(), 30));
                            rel.setMaterialId(pd.getMaterialId());
                            rel.setRelationType("PRODUCTION");
                            BigDecimal qty = pd.getActualQuantity() != null ? pd.getActualQuantity() : pd.getPlannedQuantity();
                            rel.setQuantity(qty != null ? qty : BigDecimal.ONE);
                            batchRelationshipMapper.insert(rel);
                        }
                    }
                }
            }
        }

        TraceabilityChain chain = traceabilityChainMapper.selectByProductId(product.getProductId());
        boolean isNew = (chain == null);
        if (isNew) {
            chain = new TraceabilityChain();
            chain.setProductId(product.getProductId());
            chain.setTraceNo(IdGenerator.generateTraceNo());
        }
        chain.setBatchNo(trimMax(prodBatch, 30));
        if (pickDoc != null && !notBlank(chain.getPickDocNo())) {
            chain.setPickDocNo(trimMax(pickDoc.getPickNo(), 30));
        }
        if (notBlank(workOrderNo)) {
            chain.setWorkOrderNo(trimMax(workOrderNo, 30));
        } else if (pickApp != null && !notBlank(chain.getWorkOrderNo())) {
            String wo = resolveWorkOrderNo(pickApp);
            if (notBlank(wo)) {
                chain.setWorkOrderNo(trimMax(wo, 30));
            }
        }

        enricher.enrich(chain, product);
        if (isNew) {
            traceabilityChainMapper.insert(chain);
        } else {
            traceabilityChainMapper.updateById(chain);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncOnProductQc(Long productId, String qcNo) {
        if (productId == null || !notBlank(qcNo)) {
            return;
        }
        FinishProduct product = finishProductMapper.selectById(productId);
        if (product == null) {
            return;
        }
        TraceabilityChain chain = traceabilityChainMapper.selectByProductId(productId);
        boolean isNew = (chain == null);
        if (isNew) {
            chain = new TraceabilityChain();
            chain.setProductId(productId);
            chain.setTraceNo(IdGenerator.generateTraceNo());
            chain.setBatchNo(trimMax(product.getProductionBatchNo(), 30));
        }
        chain.setQcRecordNo(trimMax(qcNo, 30));
        enricher.enrich(chain, product);
        if (isNew) {
            traceabilityChainMapper.insert(chain);
        } else {
            traceabilityChainMapper.updateById(chain);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void syncOnOutboundConfirmed(OutboundDocument document, List<OutboundDetail> details) {
        if (document == null || details == null || details.isEmpty() || outboundDetailProductMapper == null) {
            return;
        }
        for (OutboundDetail detail : details) {
            if (detail.getDetailId() == null) {
                continue;
            }
            List<com.wms.entity.OutboundDetailProduct> boundProducts =
                    outboundDetailProductMapper.selectByOutboundDetailId(detail.getDetailId());
            if (boundProducts == null || boundProducts.isEmpty()) {
                continue;
            }
            for (com.wms.entity.OutboundDetailProduct link : boundProducts) {
                FinishProduct product = finishProductMapper.selectByIdForUpdate(link.getProductId());
                if (product == null) {
                    continue;
                }
                if (!"IN_STOCK".equals(product.getStatus())) {
                    throw new BusinessException("成品序列号 " + product.getSerialNo() + " 非在库状态（当前：" + product.getStatus() + "），禁止重复出库或覆盖追溯");
                }
                finishProductMapper.updateStatus(product.getProductId(), "OUTBOUND");
                product.setStatus("OUTBOUND");

                TraceabilityChain chain = traceabilityChainMapper.selectByProductId(product.getProductId());
                boolean isNew = (chain == null);
                if (isNew) {
                    chain = new TraceabilityChain();
                    chain.setProductId(product.getProductId());
                    chain.setTraceNo(IdGenerator.generateTraceNo());
                    chain.setBatchNo(trimMax(product.getProductionBatchNo(), 30));
                }
                chain.setOutboundDocNo(trimMax(document.getOutboundNo(), 30));
                if (notBlank(document.getCustomerName())) {
                    chain.setCustomerName(trimMax(document.getCustomerName(), 100));
                }
                enricher.enrich(chain, product);
                if (isNew) {
                    traceabilityChainMapper.insert(chain);
                } else {
                    traceabilityChainMapper.updateById(chain);
                }
            }
        }
    }

    // ==================== 批次关系 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void addBatchRelationship(BatchRelationshipRequest request) {
        log.info("添加批次关系，父批次={}，子批次={}",
                request.getParentBatchNo(), request.getChildBatchNo());

        // 若未手填物料ID，自动通过子批次从入库明细反查物料ID
        if (request.getMaterialId() == null && notBlank(request.getChildBatchNo()) && inboundDetailMapper != null) {
            List<InboundDetail> inDetails = inboundDetailMapper.selectByBatchNo(request.getChildBatchNo().trim());
            if (inDetails != null && !inDetails.isEmpty()) {
                request.setMaterialId(inDetails.get(0).getMaterialId());
            }
        }
        if (request.getMaterialId() == null && notBlank(request.getChildBatchNo()) && pickDetailMapper != null) {
            List<PickDetail> pickDetails = pickDetailMapper.selectByBatchNo(request.getChildBatchNo().trim());
            if (pickDetails != null && !pickDetails.isEmpty()) {
                request.setMaterialId(pickDetails.get(0).getMaterialId());
            }
        }
        if (request.getMaterialId() == null) {
            throw new BusinessException("未找到该原料批次对应的物料，请选择物料");
        }

        BatchRelationship relationship = new BatchRelationship();
        BeanUtils.copyProperties(request, relationship);
        if (!notBlank(relationship.getRelationType())) {
            relationship.setRelationType("PRODUCTION");
        }
        if (request.getQuantity() != null && request.getQuantity() > 0) {
            relationship.setQuantity(BigDecimal.valueOf(request.getQuantity()));
        } else if (relationship.getQuantity() == null || relationship.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            relationship.setQuantity(BigDecimal.ONE);
        }
        batchRelationshipMapper.insert(relationship);

        // 自动刷新该父批次对应成品的追溯链
        if (notBlank(request.getParentBatchNo())) {
            List<FinishProduct> products = finishProductMapper.selectByBatchNo(request.getParentBatchNo().trim());
            if (products != null) {
                for (FinishProduct fp : products) {
                    TraceabilityChain chain = traceabilityChainMapper.selectByProductId(fp.getProductId());
                    boolean isNew = (chain == null);
                    if (isNew) {
                        chain = new TraceabilityChain();
                        chain.setProductId(fp.getProductId());
                        chain.setTraceNo(IdGenerator.generateTraceNo());
                        chain.setBatchNo(trimMax(fp.getProductionBatchNo(), 30));
                    }
                    if (!notBlank(chain.getRawMaterialBatch())) {
                        chain.setRawMaterialBatch(trimMax(request.getChildBatchNo(), 30));
                    }
                    enricher.enrich(chain, fp);
                    if (isNew) {
                        traceabilityChainMapper.insert(chain);
                    } else {
                        traceabilityChainMapper.updateById(chain);
                    }
                }
            }
        }
    }

    @Override
    public List<TraceResponse.BatchRelationResponse> getByParentBatchNo(String parentBatchNo) {
        return responses.convertToBatchRelationResponses(batchRelationshipMapper.selectByParentBatchNo(parentBatchNo));
    }

    @Override
    public List<TraceResponse.BatchRelationResponse> getByChildBatchNo(String childBatchNo) {
        return responses.convertToBatchRelationResponses(batchRelationshipMapper.selectByChildBatchNo(childBatchNo));
    }

    @Override
    public PageResult<TraceResponse.BatchRelationResponse> listBatchRelationships(
            String parentBatchNo, String childBatchNo, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, size);
        int offset = (safePage - 1) * safeSize;

        BatchRelationship condition = new BatchRelationship();
        condition.setParentBatchNo(parentBatchNo);
        condition.setChildBatchNo(childBatchNo);

        List<BatchRelationship> list = batchRelationshipMapper.selectPage(offset, safeSize, condition);
        Long total = batchRelationshipMapper.count(condition);

        return PageResult.of(total == null ? 0L : total, responses.convertToBatchRelationResponses(list), safePage, safeSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteBatchRelationship(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BusinessException("请选择要删除的批次关系");
        }
        for (Long id : ids) {
            BatchRelationship existing = batchRelationshipMapper.selectById(id);
            if (existing == null) {
                throw new BusinessException("批次关系不存在，ID=" + id);
            }
            batchRelationshipMapper.deleteById(id);
        }
    }

}
