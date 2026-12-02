package com.wms.service.inventory;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.InventoryQueryRequest;
import com.wms.dto.InventoryResponse;
import com.wms.dto.InventoryTransactionResponse;
import com.wms.entity.Inventory;
import com.wms.entity.InventoryTransaction;
import com.wms.entity.Location;
import com.wms.entity.Material;
import com.wms.enums.TransactionTypeEnum;
import com.wms.mapper.InventoryMapper;
import com.wms.mapper.InventoryTransactionMapper;
import com.wms.service.BasicDataCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 库存列表、明细与流水查询的批量组装逻辑（避免循环 N+1 SQL）。 */
@Log4j2
@RequiredArgsConstructor
public final class InventoryQuerySupport {

    private final InventoryMapper inventoryMapper;
    private final InventoryTransactionMapper inventoryTransactionMapper;
    private final BasicDataCacheService basicDataCacheService;

    public PageResult<InventoryResponse> list(InventoryQueryRequest request, int page, int size) {
        log.info("分页查询库存列表，page={}, size={}", page, size);

        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, size);
        int offset = (safePage - 1) * safeSize;
        List<Inventory> list = inventoryMapper.selectPage(offset, safeSize, request);
        Long total = inventoryMapper.count(request);
        if (list == null || list.isEmpty()) {
            return PageResult.of(total == null ? 0L : total, Collections.emptyList(), safePage, safeSize);
        }

        List<InventoryResponse> responses = assembleInventoryResponses(list);
        return PageResult.of(total == null ? 0L : total, responses, safePage, safeSize);
    }

    public InventoryResponse getById(Long id) {
        log.info("根据ID查询库存，id={}", id);

        Inventory entity = inventoryMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("库存记录不存在");
        }
        return assembleInventoryResponses(Collections.singletonList(entity)).get(0);
    }

    public PageResult<InventoryTransactionResponse> listTransactions(InventoryQueryRequest request, int page, int size) {
        log.info("分页查询库存流水，page={}, size={}", page, size);

        int safePage = Math.max(1, page);
        int safeSize = Math.max(1, size);
        int offset = (safePage - 1) * safeSize;
        List<InventoryTransaction> list = inventoryTransactionMapper.selectPage(offset, safeSize, request);
        Long total = inventoryTransactionMapper.count(request);
        if (list == null || list.isEmpty()) {
            return PageResult.of(total == null ? 0L : total, Collections.emptyList(), safePage, safeSize);
        }

        Set<Long> materialIds = list.stream().map(InventoryTransaction::getMaterialId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> locationIds = list.stream().map(InventoryTransaction::getLocationId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Material> materialMap = basicDataCacheService.getMaterialMap(materialIds);
        Map<Long, Location> locationMap = basicDataCacheService.getLocationMap(locationIds);

        List<InventoryTransactionResponse> responses = list.stream().map(entity -> {
            InventoryTransactionResponse response = new InventoryTransactionResponse();
            BeanUtils.copyProperties(entity, response);

            TransactionTypeEnum typeEnum = TransactionTypeEnum.getByCode(entity.getTransactionType());
            if (typeEnum != null) {
                response.setTransactionTypeDesc(typeEnum.getDesc());
            }

            Material material = materialMap.get(entity.getMaterialId());
            if (material != null) {
                response.setMaterialCode(material.getMaterialCode());
                response.setMaterialName(material.getMaterialName());
            }

            Location location = locationMap.get(entity.getLocationId());
            if (location != null) {
                response.setLocationCode(location.getLocationCode());
            }
            return response;
        }).collect(Collectors.toList());

        return PageResult.of(total == null ? 0L : total, responses, safePage, safeSize);
    }

    public List<InventoryResponse> checkWarnings() {
        log.info("检查库存预警");

        List<Inventory> list = inventoryMapper.selectList(null);
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }
        return assembleInventoryResponses(list);
    }

    public List<InventoryResponse> assembleInventoryResponses(List<Inventory> list) {
        Set<Long> materialIds = list.stream().map(Inventory::getMaterialId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> locationIds = list.stream().map(Inventory::getLocationId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Material> materialMap = basicDataCacheService.getMaterialMap(materialIds);
        Map<Long, Location> locationMap = basicDataCacheService.getLocationMap(locationIds);

        return list.stream().map(entity -> {
            InventoryResponse response = new InventoryResponse();
            BeanUtils.copyProperties(entity, response);

            Material material = materialMap.get(entity.getMaterialId());
            if (material != null) {
                response.setMaterialCode(material.getMaterialCode());
                response.setMaterialName(material.getMaterialName());
                response.setCategory(material.getCategory());
                response.setUnit(material.getUnit());
            }

            Location location = locationMap.get(entity.getLocationId());
            if (location != null) {
                response.setLocationCode(location.getLocationCode());
                response.setLocationName(location.getLocationName());
            }

            BigDecimal qty = entity.getQuantity() == null ? BigDecimal.ZERO : entity.getQuantity();
            BigDecimal locked = entity.getLockedQuantity() == null ? BigDecimal.ZERO : entity.getLockedQuantity();
            response.setAvailableQuantity(qty.subtract(locked));
            return response;
        }).collect(Collectors.toList());
    }
}
