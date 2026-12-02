package com.wms.service.trace;

import com.wms.entity.*;
import com.wms.mapper.*;
import com.wms.service.BasicDataCacheService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import java.util.List;
import static com.wms.service.trace.TraceValues.*;

/** 按采购、领料、质检、出库补齐追溯字段；不自行写入追溯链或开启事务。 */
@Component
@RequiredArgsConstructor
public class TraceChainEnricher {
    private final BatchRelationshipMapper batchRelationshipMapper;
    private final BasicDataCacheService basicDataCacheService;
    private final InboundDetailMapper inboundDetailMapper;
    private final InboundDocumentMapper inboundDocumentMapper;
    private final PurchaseOrderMapper purchaseOrderMapper;
    private final PickDetailMapper pickDetailMapper;
    private final PickDocumentMapper pickDocumentMapper;
    private final PickApplicationMapper pickApplicationMapper;
    private final ProductQcRecordMapper productQcRecordMapper;
    private final OutboundDetailMapper outboundDetailMapper;
    private final OutboundDocumentMapper outboundDocumentMapper;

    public boolean enrich(TraceabilityChain chain, FinishProduct product) {
        if (chain == null || product == null) return false;
        boolean changed = enrichBatch(chain, product);
        RawMaterialInfo raw = enrichRawMaterial(chain);
        changed |= raw.changed();
        changed |= enrichSupplier(chain, product, raw.materialId());
        changed |= enrichPick(chain);
        changed |= enrichWorkOrder(chain);
        changed |= enrichQc(chain, product);
        changed |= enrichOutbound(chain, product);
        return changed;
    }

    private boolean enrichBatch(TraceabilityChain chain, FinishProduct product) {
        boolean changed = false;
        // 1. 成品批次号
        if (!notBlank(chain.getBatchNo()) && notBlank(product.getProductionBatchNo())) {
            chain.setBatchNo(trimMax(product.getProductionBatchNo(), 30));
            changed = true;
        }
        return changed;
    }

    private RawMaterialInfo enrichRawMaterial(TraceabilityChain chain) {
        boolean changed = false;
        // 2. 通过批次关系查找原料批次号与原料物料ID
        Long rawMaterialId = null;
        if (notBlank(chain.getBatchNo())) {
            List<BatchRelationship> childRels = batchRelationshipMapper.selectByParentBatchNo(chain.getBatchNo());
            if (childRels != null && !childRels.isEmpty()) {
                BatchRelationship primaryRel = childRels.get(0);
                rawMaterialId = primaryRel.getMaterialId();
                if (!notBlank(chain.getRawMaterialBatch()) && notBlank(primaryRel.getChildBatchNo())) {
                    chain.setRawMaterialBatch(trimMax(primaryRel.getChildBatchNo(), 30));
                    changed = true;
                }
            }
        }

        // 3. 通过原料批次反查「原料入库单号」与「供应商ID」
        String rawBatch = chain.getRawMaterialBatch();
        if (notBlank(rawBatch) && inboundDetailMapper != null) {
            List<InboundDetail> inDetails = inboundDetailMapper.selectByBatchNo(rawBatch.trim());
            if (inDetails != null && !inDetails.isEmpty()) {
                InboundDetail inDetail = inDetails.get(0);
                if (rawMaterialId == null) {
                    rawMaterialId = inDetail.getMaterialId();
                }
                if (inDetail.getInboundId() != null && inboundDocumentMapper != null) {
                    InboundDocument inDoc = inboundDocumentMapper.selectById(inDetail.getInboundId());
                    if (inDoc != null) {
                        if (!notBlank(chain.getInboundDocNo()) && notBlank(inDoc.getInboundNo())) {
                            chain.setInboundDocNo(trimMax(inDoc.getInboundNo(), 30));
                            changed = true;
                        }
                        if (chain.getSupplierId() == null && inDoc.getPoId() != null && purchaseOrderMapper != null) {
                            PurchaseOrder po = purchaseOrderMapper.selectById(inDoc.getPoId());
                            if (po != null && po.getSupplierId() != null) {
                                chain.setSupplierId(po.getSupplierId());
                                changed = true;
                            }
                        }
                    }
                }
            }
        }
        return new RawMaterialInfo(rawMaterialId, changed);
    }

    private boolean enrichSupplier(TraceabilityChain chain, FinishProduct product, Long rawMaterialId) {
        boolean changed = false;
        // 供应商兜底：从原料默认供应商或成品关联物料默认供应商读取
        if (chain.getSupplierId() == null && basicDataCacheService != null) {
            Long lookupMatId = rawMaterialId != null ? rawMaterialId : product.getMaterialId();
            if (lookupMatId != null) {
                Material mat = basicDataCacheService.getMaterial(lookupMatId);
                if (mat != null && mat.getSupplierId() != null) {
                    chain.setSupplierId(mat.getSupplierId());
                    changed = true;
                }
            }
        }
        return changed;
    }

    private boolean enrichPick(TraceabilityChain chain) {
        boolean changed = false;
        String rawBatch = chain.getRawMaterialBatch();
        // 4. 通过原料批次反查「生产领料单号」与「生产工单号」
        if (notBlank(rawBatch) && pickDetailMapper != null && pickDocumentMapper != null) {
            List<PickDetail> pickDetails = pickDetailMapper.selectByBatchNo(rawBatch.trim());
            if (pickDetails != null && !pickDetails.isEmpty()) {
                for (PickDetail pd : pickDetails) {
                    PickDocument pDoc = pd.getPickId() == null ? null : pickDocumentMapper.selectById(pd.getPickId());
                    if (pDoc != null) {
                        if (!notBlank(chain.getPickDocNo()) && notBlank(pDoc.getPickNo())) {
                            chain.setPickDocNo(trimMax(pDoc.getPickNo(), 30));
                            changed = true;
                        }
                        if (!notBlank(chain.getWorkOrderNo()) && pDoc.getApplicationId() != null && pickApplicationMapper != null) {
                            PickApplication app = pickApplicationMapper.selectById(pDoc.getApplicationId());
                            String wo = resolveWorkOrderNo(app);
                            if (notBlank(wo)) {
                                chain.setWorkOrderNo(trimMax(wo, 30));
                                changed = true;
                            }
                        }
                        break;
                    }
                }
            }
        }
        return changed;
    }

    private boolean enrichWorkOrder(TraceabilityChain chain) {
        boolean changed = false;
        // 生产工单号兜底：若仍无工单号，根据成品生产批次生成稳定的工单标识
        if (!notBlank(chain.getWorkOrderNo()) && notBlank(chain.getBatchNo())) {
            String derivedWo = "WO-" + chain.getBatchNo().replaceFirst("^(PB-|BATCH-)", "");
            chain.setWorkOrderNo(trimMax(derivedWo, 30));
            changed = true;
        }
        return changed;
    }

    private boolean enrichQc(TraceabilityChain chain, FinishProduct product) {
        boolean changed = false;
        // 5. 通过成品ID反查最新「成品质检记录编号」
        if (!notBlank(chain.getQcRecordNo()) && productQcRecordMapper != null && product.getProductId() != null) {
            List<ProductQcRecord> qcRecords = productQcRecordMapper.selectByProductId(product.getProductId());
            if (qcRecords != null && !qcRecords.isEmpty()) {
                ProductQcRecord latest = qcRecords.get(0);
                if (notBlank(latest.getQcNo())) {
                    chain.setQcRecordNo(trimMax(latest.getQcNo(), 30));
                    changed = true;
                }
            }
        }
        return changed;
    }

    private boolean enrichOutbound(TraceabilityChain chain, FinishProduct product) {
        boolean changed = false;
        // 6. 通过成品批次号（或已出库成品物料）反查「销售出库单编号」与「客户名称」
        if ((!notBlank(chain.getOutboundDocNo()) || !notBlank(chain.getCustomerName()))
                && outboundDetailMapper != null && outboundDocumentMapper != null) {
            OutboundDocument matchedOutDoc = findMatchedOutboundDoc(chain.getBatchNo(), product);
            if (matchedOutDoc != null) {
                if (!notBlank(chain.getOutboundDocNo()) && notBlank(matchedOutDoc.getOutboundNo())) {
                    chain.setOutboundDocNo(trimMax(matchedOutDoc.getOutboundNo(), 30));
                    changed = true;
                }
                if (!notBlank(chain.getCustomerName())) {
                    String cust = resolveCustomerName(matchedOutDoc);
                    if (notBlank(cust)) {
                        chain.setCustomerName(trimMax(cust, 100));
                        changed = true;
                    }
                }
            }
        }
        return changed;
    }

    private OutboundDocument findMatchedOutboundDoc(String prodBatchNo, FinishProduct product) {
        if (notBlank(prodBatchNo)) {
            List<OutboundDetail> details = outboundDetailMapper.selectByBatchNo(prodBatchNo.trim());
            OutboundDocument doc = pickBestOutboundDoc(details);
            if (doc != null) {
                return doc;
            }
        }
        if (product != null && "OUTBOUND".equals(product.getStatus()) && product.getMaterialId() != null) {
            List<OutboundDetail> details = outboundDetailMapper.selectByMaterialId(product.getMaterialId());
            return pickBestOutboundDoc(details);
        }
        return null;
    }

    private OutboundDocument pickBestOutboundDoc(List<OutboundDetail> details) {
        if (details == null || details.isEmpty()) {
            return null;
        }
        OutboundDocument fallback = null;
        for (OutboundDetail d : details) {
            if (d.getOutboundId() == null) {
                continue;
            }
            OutboundDocument doc = outboundDocumentMapper.selectById(d.getOutboundId());
            if (doc == null || "CANCELLED".equals(doc.getStatus())) {
                continue;
            }
            if ("COMPLETED".equals(doc.getStatus()) || "OUTBOUND".equals(doc.getStatus())) {
                return doc;
            }
            if (fallback == null) {
                fallback = doc;
            }
        }
        return fallback;
    }

    private String resolveCustomerName(OutboundDocument doc) {
        if (doc == null) {
            return null;
        }
        if (notBlank(doc.getCustomerName())) {
            return doc.getCustomerName().trim();
        }
        if (notBlank(doc.getRemark())) {
            String r = doc.getRemark().trim();
            if (r.startsWith("客户：") || r.startsWith("客户:")) {
                return r.substring(3).trim();
            }
        }
        return null;
    }

    private record RawMaterialInfo(Long materialId, boolean changed) { }
}
