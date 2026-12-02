package com.wms.service.outbound;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.OutboundItemResponse;
import com.wms.dto.OutboundResponse;
import com.wms.entity.Location;
import com.wms.entity.Material;
import com.wms.entity.OutboundDetail;
import com.wms.entity.OutboundDetailProduct;
import com.wms.entity.OutboundDocument;
import com.wms.entity.Storage;
import com.wms.mapper.OutboundDetailMapper;
import com.wms.mapper.OutboundDetailProductMapper;
import com.wms.mapper.OutboundDocumentMapper;
import com.wms.service.BasicDataCacheService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 出库单分页列表与详情批量组装。 */
@RequiredArgsConstructor
public final class OutboundQuerySupport {

    private final OutboundDocumentMapper outboundDocumentMapper;
    private final OutboundDetailMapper outboundDetailMapper;
    private final BasicDataCacheService basicDataCacheService;

    public OutboundResponse getById(Long id, OutboundDetailProductMapper outboundDetailProductMapper) {
        OutboundDocument document = outboundDocumentMapper.selectById(id);
        if (document == null) {
            throw new BusinessException("出库单不存在");
        }

        OutboundResponse response = new OutboundResponse();
        BeanUtils.copyProperties(document, response);

        List<OutboundDetail> details = outboundDetailMapper.selectByOutboundId(id);
        if (details == null || details.isEmpty()) {
            response.setDetails(Collections.emptyList());
        } else {
            Set<Long> materialIds = details.stream().map(OutboundDetail::getMaterialId).filter(Objects::nonNull).collect(Collectors.toSet());
            Set<Long> locationIds = details.stream().map(OutboundDetail::getLocationId).filter(Objects::nonNull).collect(Collectors.toSet());
            Map<Long, Material> materialMap = basicDataCacheService.getMaterialMap(materialIds);
            Map<Long, Location> locationMap = basicDataCacheService.getLocationMap(locationIds);

            List<OutboundItemResponse> itemResponses = details.stream().map(detail -> {
                OutboundItemResponse itemResp = new OutboundItemResponse();
                BeanUtils.copyProperties(detail, itemResp);
                Material material = materialMap.get(detail.getMaterialId());
                if (material != null) {
                    itemResp.setMaterialName(material.getMaterialName());
                    itemResp.setMaterialCode(material.getMaterialCode());
                }
                Location location = locationMap.get(detail.getLocationId());
                if (location != null) {
                    itemResp.setLocationCode(location.getLocationCode());
                }
                if (outboundDetailProductMapper != null) {
                    List<OutboundDetailProduct> bound = outboundDetailProductMapper.selectByOutboundDetailId(detail.getDetailId());
                    if (bound != null && !bound.isEmpty()) {
                        itemResp.setProductIds(bound.stream().map(OutboundDetailProduct::getProductId).collect(Collectors.toList()));
                        itemResp.setSerialNos(bound.stream().map(OutboundDetailProduct::getSerialNo).collect(Collectors.toList()));
                    }
                }
                return itemResp;
            }).collect(Collectors.toList());
            response.setDetails(itemResponses);
        }

        Storage storage = basicDataCacheService.getStorage(document.getStorageId());
        if (storage != null) {
            response.setStorageName(storage.getStorageName());
        }

        return response;
    }

    public PageResult<OutboundResponse> page(Integer pageNum, Integer pageSize, String keyword, String outboundType) {
        int safePage = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int safeSize = pageSize == null || pageSize < 1 ? 10 : pageSize;
        int offset = (safePage - 1) * safeSize;
        String outboundNo = keyword != null && !keyword.trim().isEmpty() ? keyword.trim() : null;

        List<OutboundDocument> list = outboundDocumentMapper.selectPage(offset, safeSize, outboundNo, outboundType, null);
        Long total = outboundDocumentMapper.count(outboundNo, outboundType, null);
        if (list == null || list.isEmpty()) {
            return PageResult.of(total, Collections.emptyList(), safePage, safeSize);
        }

        Set<Long> storageIds = list.stream().map(OutboundDocument::getStorageId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Storage> storageMap = basicDataCacheService.getStorageMap(storageIds);

        List<OutboundResponse> responses = list.stream().map(doc -> {
            OutboundResponse response = new OutboundResponse();
            BeanUtils.copyProperties(doc, response);
            Storage storage = storageMap.get(doc.getStorageId());
            if (storage != null) {
                response.setStorageName(storage.getStorageName());
            }
            return response;
        }).collect(Collectors.toList());

        return PageResult.of(total, responses, safePage, safeSize);
    }
}
