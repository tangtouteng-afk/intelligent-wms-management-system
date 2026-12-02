package com.wms.service.outbound;

import com.wms.common.exception.BusinessException;
import com.wms.dto.OutboundItemRequest;
import com.wms.dto.OutboundRequest;
import com.wms.entity.Location;
import com.wms.entity.Material;
import com.wms.entity.OutboundDetail;
import com.wms.entity.OutboundDocument;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import com.wms.entity.Storage;
import com.wms.enums.OutboundTypeEnum;
import com.wms.mapper.OutboundDetailProductMapper;
import com.wms.mapper.OutboundDocumentMapper;
import com.wms.mapper.PickDetailMapper;
import com.wms.mapper.PickDocumentMapper;
import com.wms.service.BasicDataCacheService;
import lombok.RequiredArgsConstructor;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 出库单类型、明细与来源领料单一致性校验。 */
@RequiredArgsConstructor
public final class OutboundValidator {

    private final OutboundDocumentMapper outboundDocumentMapper;
    private final PickDocumentMapper pickDocumentMapper;
    private final BasicDataCacheService basicDataCacheService;

    public void validateSourceType(OutboundRequest request) {
        String type = request.getOutboundType();
        if (type == null || type.isBlank()) type = "SALE";
        if (!OutboundTypeEnum.isValid(type)) throw new BusinessException("出库类型无效");
        request.setOutboundType(type);
        if ("PICK".equals(type) != (request.getPickId() != null)) {
            throw new BusinessException("领料出库须关联已完成领料单，其他出库类型不得关联领料单");
        }
    }

    public BigDecimal validateDetails(OutboundRequest request) {
        Storage storage = basicDataCacheService.getStorage(request.getStorageId());
        if (storage == null || Integer.valueOf(0).equals(storage.getStatus())) {
            throw new BusinessException("仓库不存在");
        }
        if (request.getDetails() == null || request.getDetails().isEmpty()) {
            throw new BusinessException("出库明细不能为空");
        }
        if (request.getDetails().stream().anyMatch(Objects::isNull)) {
            throw new BusinessException("出库明细不能为空行");
        }

        Set<Long> materialIds = request.getDetails().stream()
                .map(OutboundItemRequest::getMaterialId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> locationIds = request.getDetails().stream()
                .map(OutboundItemRequest::getLocationId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Material> materialMap = basicDataCacheService.getMaterialMap(materialIds);
        Map<Long, Location> locationMap = basicDataCacheService.getLocationMap(locationIds);

        BigDecimal totalQuantity = BigDecimal.ZERO;
        for (OutboundItemRequest itemReq : request.getDetails()) {
            if (!materialMap.containsKey(itemReq.getMaterialId())) {
                throw new BusinessException("物料不存在: " + itemReq.getMaterialId());
            }
            Location location = locationMap.get(itemReq.getLocationId());
            if (location == null || !request.getStorageId().equals(location.getStorageId()) || Integer.valueOf(0).equals(location.getStatus())) {
                throw new BusinessException("出库库位须属于所选仓库且已启用");
            }
            if (itemReq.getQuantity() == null || itemReq.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
                throw new BusinessException("出库数量必须大于0");
            }
            totalQuantity = totalQuantity.add(itemReq.getQuantity());
        }

        return totalQuantity;
    }

    public boolean validateIssuedPick(OutboundDocument document, List<OutboundDetail> details,
                                      PickDetailMapper pickDetailMapper,
                                      OutboundDetailProductMapper outboundDetailProductMapper) {
        if (!"PICK".equals(document.getOutboundType())) {
            if (document.getPickId() != null) throw new BusinessException("非领料出库不得引用领料单，请更正草稿");
            return false;
        }
        if (document.getPickId() == null) throw new BusinessException("领料出库须关联已完成领料单");
        PickDocument pick = pickDocumentMapper.selectByIdForUpdate(document.getPickId());
        if (pick == null || !"COMPLETED".equals(pick.getStatus())
                || !Objects.equals(pick.getStorageId(), document.getStorageId())) {
            throw new BusinessException("来源领料单须已完成且属于同一仓库");
        }
        if (outboundDocumentMapper.selectPickReceiptForUpdate(pick.getPickId()) != null) {
            throw new BusinessException("该领料单已关联完成的出库单，不得重复引用");
        }
        Map<List<Object>, BigDecimal> issued = new HashMap<>();
        for (PickDetail line : pickDetailMapper.selectByPickId(pick.getPickId())) {
            BigDecimal actual = line.getActualQuantity() == null ? BigDecimal.ZERO : line.getActualQuantity();
            if (actual.signum() > 0) {
                issued.merge(stockKey(line.getMaterialId(), line.getLocationId(), line.getBatchNo()), actual, BigDecimal::add);
            }
        }
        Map<List<Object>, BigDecimal> requested = new HashMap<>();
        for (OutboundDetail line : details) {
            if (outboundDetailProductMapper != null && !outboundDetailProductMapper.selectByOutboundDetailId(line.getDetailId()).isEmpty()) {
                throw new BusinessException("领料来源出库不支持成品序列号");
            }
            requested.merge(stockKey(line.getMaterialId(), line.getLocationId(), line.getBatchNo()), line.getQuantity(), BigDecimal::add);
        }
        if (!issued.keySet().equals(requested.keySet()) || issued.entrySet().stream()
                .anyMatch(e -> e.getValue().compareTo(requested.get(e.getKey())) != 0)) {
            throw new BusinessException("出库物料、库位、批次及数量须与来源领料单实发明细完全一致");
        }
        outboundDocumentMapper.claimPickReceipt(pick.getPickId(), document.getOutboundId());
        return true;
    }

    private static List<Object> stockKey(Long material, Long location, String batch) {
        return Arrays.asList(material, location, batch == null ? "" : batch.trim());
    }
}
