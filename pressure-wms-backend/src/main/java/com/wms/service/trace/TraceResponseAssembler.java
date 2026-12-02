package com.wms.service.trace;

import com.wms.dto.TraceResponse;
import com.wms.entity.BatchRelationship;
import com.wms.entity.FinishProduct;
import com.wms.entity.Material;
import com.wms.entity.Supplier;
import com.wms.entity.TraceabilityChain;
import com.wms.mapper.FinishProductMapper;
import com.wms.mapper.SupplierMapper;
import com.wms.mapper.BatchRelationshipMapper;
import com.wms.service.BasicDataCacheService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import static com.wms.service.trace.TraceValues.notBlank;

/** 追溯及批次关系的展示字段组装，不写入追溯记录。 */
@RequiredArgsConstructor
public final class TraceResponseAssembler {
    private final FinishProductMapper finishProductMapper;
    private final SupplierMapper supplierMapper;
    private final BasicDataCacheService basicDataCacheService;
    private final BatchRelationshipMapper batchRelationshipMapper;
    private final TraceChainEnricher enricher;

    public TraceResponse convertSingleToResponse(TraceabilityChain chain) {
        List<TraceResponse> list = convertBatchToResponses(Collections.singletonList(chain));
        return list.isEmpty() ? new TraceResponse() : list.get(0);
    }

    public List<TraceResponse> convertBatchToResponses(List<TraceabilityChain> chains) {
        if (chains == null || chains.isEmpty()) {
            return Collections.emptyList();
        }

        Map<Long, FinishProduct> productMap = new HashMap<>();
        Set<Long> materialIds = new HashSet<>();
        Set<Long> supplierIds = new HashSet<>();

        for (TraceabilityChain c : chains) {
            if (c.getProductId() != null && !productMap.containsKey(c.getProductId())) {
                FinishProduct fp = finishProductMapper.selectById(c.getProductId());
                if (fp != null) {
                    productMap.put(c.getProductId(), fp);
                    enricher.enrich(c, fp);
                    if (fp.getMaterialId() != null) {
                        materialIds.add(fp.getMaterialId());
                    }
                }
            }
            if (c.getSupplierId() != null) {
                supplierIds.add(c.getSupplierId());
            }
        }

        Map<Long, Material> materialMap = basicDataCacheService != null && !materialIds.isEmpty()
                ? basicDataCacheService.getMaterialMap(materialIds) : Collections.emptyMap();

        Map<Long, String> supplierNameMap = new HashMap<>();
        for (Long supId : supplierIds) {
            Supplier s = supplierMapper.selectById(supId);
            if (s != null) {
                supplierNameMap.put(supId, s.getSupplierName());
            }
        }

        return chains.stream().map(chain -> {
            TraceResponse response = new TraceResponse();
            BeanUtils.copyProperties(chain, response);
            FinishProduct fp = productMap.get(chain.getProductId());
            if (fp != null) {
                response.setSerialNo(fp.getSerialNo());
                Material mat = materialMap.get(fp.getMaterialId());
                if (mat != null) {
                    response.setProductName(mat.getMaterialName());
                }
            }
            if (chain.getSupplierId() != null) {
                response.setSupplierName(supplierNameMap.get(chain.getSupplierId()));
            }
            return response;
        }).collect(Collectors.toList());
    }

    public TraceResponse buildFullResponse(TraceabilityChain chain, FinishProduct product) {
        TraceResponse response = new TraceResponse();
        BeanUtils.copyProperties(chain, response);
        response.setSerialNo(product.getSerialNo());

        if (basicDataCacheService != null && product.getMaterialId() != null) {
            Material material = basicDataCacheService.getMaterial(product.getMaterialId());
            if (material != null) {
                response.setProductName(material.getMaterialName());
            }
        }

        if (chain.getSupplierId() != null) {
            Supplier supplier = supplierMapper.selectById(chain.getSupplierId());
            if (supplier != null) {
                response.setSupplierName(supplier.getSupplierName());
            }
        }

        String prodBatch = notBlank(chain.getBatchNo()) ? chain.getBatchNo() : product.getProductionBatchNo();
        if (notBlank(prodBatch)) {
            List<BatchRelationship> childRelations = batchRelationshipMapper.selectByParentBatchNo(prodBatch);
            response.setChildBatches(convertToBatchRelationResponses(childRelations));

            List<BatchRelationship> parentRelations = batchRelationshipMapper.selectByChildBatchNo(prodBatch);
            response.setParentBatches(convertToBatchRelationResponses(parentRelations));
        }
        return response;
    }

    public List<TraceResponse.BatchRelationResponse> convertToBatchRelationResponses(List<BatchRelationship> list) {
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> materialIds = list.stream()
                .map(BatchRelationship::getMaterialId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, Material> materialMap = basicDataCacheService != null
                ? basicDataCacheService.getMaterialMap(materialIds) : Collections.emptyMap();

        return list.stream().map(relationship -> {
            TraceResponse.BatchRelationResponse response = new TraceResponse.BatchRelationResponse();
            BeanUtils.copyProperties(relationship, response);
            if (relationship.getQuantity() != null) {
                response.setQuantity(relationship.getQuantity().doubleValue());
            }

            String relationType = relationship.getRelationType();
            if ("PRODUCTION".equals(relationType)) {
                response.setRelationTypeDesc("生产消耗");
            } else if ("ASSEMBLY".equals(relationType)) {
                response.setRelationTypeDesc("组装使用");
            }

            Material material = materialMap.get(relationship.getMaterialId());
            if (material != null) {
                response.setMaterialName(material.getMaterialName());
                response.setMaterialCode(material.getMaterialCode());
            }
            return response;
        }).collect(Collectors.toList());
    }
}
