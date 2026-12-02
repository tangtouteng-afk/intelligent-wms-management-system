package com.wms.service.inbound;

import com.wms.common.exception.BusinessException;
import com.wms.entity.InboundDetail;
import com.wms.entity.InboundDocument;
import com.wms.enums.InboundTypeEnum;
import com.wms.mapper.InboundDetailMapper;
import com.wms.mapper.LocationMapper;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/** 入库单明细校验与生产成品序列号预占。 */
@RequiredArgsConstructor
public final class InboundValidator {

    private final InboundDetailMapper inboundDetailMapper;
    private final LocationMapper locationMapper;

    public void validateInbound(InboundDocument document, List<InboundDetail> details) {
        if (document == null) {
            throw new BusinessException("入库单信息不能为空");
        }
        if (details == null || details.isEmpty()) {
            throw new BusinessException("入库单明细不能为空");
        }
        if (document.getStorageId() == null) {
            throw new BusinessException("目标仓库不能为空");
        }
        if (document.getOperatorId() == null) {
            throw new BusinessException("操作人不能为空");
        }
        Set<Long> locations = locationMapper.activeIdsInStorage(document.getStorageId());
        for (InboundDetail detail : details) {
            if (detail.getMaterialId() == null) {
                throw new BusinessException("物料ID不能为空");
            }
            if (!locations.contains(detail.getLocationId())) {
                throw new BusinessException("库位须属于所选仓库且已启用");
            }
            if (detail.getQuantity() == null || detail.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("入库数量必须大于0");
            }
        }
    }

    public void reserveSerials(InboundDocument document, InboundDetail detail) {
        List<String> serialNos = detail.getSerialNos();
        if (serialNos == null || serialNos.isEmpty()) {
            if (InboundTypeEnum.PRODUCTION.getCode().equals(document.getInboundType())
                    && inboundDetailMapper.countBatchProducts(detail.getMaterialId(), detail.getBatchNo()) > 0) {
                throw new BusinessException("本批成品须填写对应的序列号");
            }
            return;
        }
        if (!InboundTypeEnum.PRODUCTION.getCode().equals(document.getInboundType())) {
            throw new BusinessException("成品序列号须通过生产入库单上架");
        }
        if (BigDecimal.valueOf(serialNos.size()).compareTo(detail.getQuantity()) != 0
                || inboundDetailMapper.reserveProducts(detail) != serialNos.size()) {
            throw new BusinessException("请核对序列号数量、物料和生产批次，每个序列号只能关联一条待入库明细");
        }
    }
}
