package com.wms.service.outbound;

import com.wms.common.exception.BusinessException;
import com.wms.entity.FinishProduct;
import com.wms.entity.InboundDetail;
import com.wms.entity.OutboundDetail;
import com.wms.entity.OutboundDetailProduct;
import com.wms.mapper.FinishProductMapper;
import com.wms.mapper.InboundDetailMapper;
import com.wms.mapper.OutboundDetailProductMapper;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/** 出库单成品序列号绑定与在库/库位一致性校验（参与调用方事务）。 */
public final class OutboundProductBinder {

    public void bindOutboundProducts(Long outboundId, OutboundDetail detail, List<Long> productIds,
                                     OutboundDetailProductMapper outboundDetailProductMapper,
                                     FinishProductMapper finishProductMapper,
                                     InboundDetailMapper inboundDetailMapper) {
        if (outboundDetailProductMapper == null || finishProductMapper == null) {
            return;
        }
        if (productIds != null && !productIds.isEmpty()) {
            List<Long> distinctIds = productIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
            if (distinctIds.size() != productIds.size()) {
                throw new BusinessException("出库成品序列号存在重复项");
            }
            int expectedCount;
            try {
                expectedCount = detail.getQuantity().intValueExact();
            } catch (ArithmeticException ex) {
                throw new BusinessException("按序列号出库的成品数量必须为整数");
            }
            if (distinctIds.size() != expectedCount) {
                throw new BusinessException("选中的成品序列号数量（" + distinctIds.size() + "）与出库数量（" + expectedCount + "）不一致");
            }
            for (Long productId : distinctIds) {
                FinishProduct product = finishProductMapper.selectById(productId);
                if (product == null) {
                    throw new BusinessException("成品档案不存在，ID：" + productId);
                }
                if (!"IN_STOCK".equals(product.getStatus())) {
                    throw new BusinessException("成品 " + product.getSerialNo() + " 当前状态非在库（" + product.getStatus() + "），无法出库");
                }
                validateProductLocation(product, detail, inboundDetailMapper);
                if (detail.getMaterialId() != null && product.getMaterialId() != null
                        && !detail.getMaterialId().equals(product.getMaterialId())) {
                    throw new BusinessException("成品 " + product.getSerialNo() + " 与出库明细物料不匹配");
                }
                if (detail.getBatchNo() != null && !detail.getBatchNo().trim().isEmpty()
                        && product.getProductionBatchNo() != null
                        && !detail.getBatchNo().trim().equals(product.getProductionBatchNo().trim())) {
                    throw new BusinessException("成品 " + product.getSerialNo() + " 与出库明细批次号不匹配");
                }
                if (outboundDetailProductMapper.selectByProductId(productId) != null) {
                    throw new BusinessException("成品 " + product.getSerialNo() + " 已被其他出库单占用");
                }
                OutboundDetailProduct link = new OutboundDetailProduct();
                link.setOutboundId(outboundId);
                link.setOutboundDetailId(detail.getDetailId());
                link.setProductId(productId);
                link.setSerialNo(product.getSerialNo());
                outboundDetailProductMapper.insert(link);
            }
            return;
        }

        // 未传 productIds 时，若该批次+物料存在在库序列号成品，强制要求指定序列号
        if (detail.getBatchNo() != null && !detail.getBatchNo().trim().isEmpty()) {
            List<FinishProduct> batchProducts = finishProductMapper.selectByBatchNo(detail.getBatchNo().trim());
            if (batchProducts != null) {
                boolean hasInStockFinishProduct = batchProducts.stream().anyMatch(p ->
                        "IN_STOCK".equals(p.getStatus())
                                && (detail.getMaterialId() == null || p.getMaterialId() == null
                                || detail.getMaterialId().equals(p.getMaterialId())));
                if (hasInStockFinishProduct) {
                    throw new BusinessException("批次 " + detail.getBatchNo().trim() + " 存在按序列号管理的在库成品，请选择具体出库序列号");
                }
            }
        }
    }

    public void validateBoundProductLocations(List<OutboundDetail> details,
                                              OutboundDetailProductMapper outboundDetailProductMapper,
                                              FinishProductMapper finishProductMapper,
                                              InboundDetailMapper inboundDetailMapper) {
        if (outboundDetailProductMapper == null || finishProductMapper == null) return;
        for (OutboundDetail detail : details) {
            for (OutboundDetailProduct link : outboundDetailProductMapper.selectByOutboundDetailId(detail.getDetailId())) {
                FinishProduct product = finishProductMapper.selectByIdForUpdate(link.getProductId());
                if (product == null || !"IN_STOCK".equals(product.getStatus())) {
                    throw new BusinessException("所选序列号已不在库");
                }
                validateProductLocation(product, detail, inboundDetailMapper);
            }
        }
    }

    private void validateProductLocation(FinishProduct product, OutboundDetail detail, InboundDetailMapper inboundDetailMapper) {
        InboundDetail receipt = product.getInboundDetailId() == null ? null
                : inboundDetailMapper.selectById(product.getInboundDetailId());
        if (receipt == null || !Objects.equals(receipt.getLocationId(), detail.getLocationId())
                || !Objects.equals(product.getMaterialId(), detail.getMaterialId())
                || !Objects.equals(product.getProductionBatchNo(), detail.getBatchNo())) {
            throw new BusinessException("成品 " + product.getSerialNo() + " 的物料、批次或实际入库库位不匹配；历史无凭证成品请先核对入库来源");
        }
    }
}
