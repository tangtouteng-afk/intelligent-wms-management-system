package com.wms.controller;

import com.wms.common.Result;
import com.wms.entity.Inventory;
import com.wms.entity.Location;
import com.wms.entity.Material;
import com.wms.entity.Storage;
import com.wms.mapper.InventoryMapper;
import com.wms.service.BasicDataCacheService;
import com.wms.util.IdGenerator;
import org.apache.shiro.authz.annotation.Logical;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 统一单号 / 批次号预生成与在库批次联动查询接口（供前端表单自动预填、FIFO选批次一键带出使用）
 */
@RestController
@RequestMapping("/api/common")
public class CodeGeneratorController {

    @Autowired(required = false)
    private InventoryMapper inventoryMapper;

    @Autowired(required = false)
    private com.wms.mapper.InboundDetailMapper inboundDetailMapper;

    @Autowired(required = false)
    private BasicDataCacheService basicDataCacheService;

    @GetMapping("/next-code")
    public Result<String> nextCode(@RequestParam("type") String type) {
        return Result.success(IdGenerator.generateByType(type));
    }

    @GetMapping("/next-codes")
    public Result<Map<String, String>> nextCodes(@RequestParam("types") String types) {
        Map<String, String> result = new LinkedHashMap<>();
        if (types != null && !types.trim().isEmpty()) {
            for (String raw : types.split(",")) {
                String t = raw == null ? "" : raw.trim();
                if (!t.isEmpty()) {
                    result.put(t, IdGenerator.generateByType(t));
                }
            }
        }
        return Result.success(result);
    }

    /**
     * 查询可用库存批次选项（按 FIFO 先进先出排序），供领料单、销售出库单、批次关系弹窗一键带出库位+批次+可用库存+单价
     */
    @RequiresPermissions("inventory:stock:query")
    @GetMapping("/stock-batches")
    public Result<List<Map<String, Object>>> listStockBatches(
            @RequestParam(value = "materialId", required = false) Long materialId,
            @RequestParam(value = "storageId", required = false) Long storageId,
            @RequestParam(value = "onlyAvailable", defaultValue = "true") boolean onlyAvailable) {
        if (inventoryMapper == null) {
            return Result.success(Collections.emptyList());
        }
        Inventory cond = new Inventory();
        cond.setMaterialId(materialId);
        List<Inventory> list = inventoryMapper.selectList(cond);
        if (list == null || list.isEmpty()) {
            return Result.success(Collections.emptyList());
        }

        Set<Long> matIds = list.stream().map(Inventory::getMaterialId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> locIds = list.stream().map(Inventory::getLocationId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Material> matMap = basicDataCacheService != null
                ? basicDataCacheService.getMaterialMap(matIds) : Collections.emptyMap();
        Map<Long, Location> locMap = basicDataCacheService != null
                ? basicDataCacheService.getLocationMap(locIds) : Collections.emptyMap();
        Set<Long> stIds = locMap.values().stream().map(Location::getStorageId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Storage> stMap = basicDataCacheService != null && !stIds.isEmpty()
                ? basicDataCacheService.getStorageMap(stIds) : Collections.emptyMap();

        // FIFO 排序：最早入库时间优先，其次 inventoryId 升序
        List<Inventory> sorted = new ArrayList<>(list);
        sorted.sort(Comparator
                .comparing(Inventory::getLastInboundTime, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Inventory::getInventoryId, Comparator.nullsLast(Comparator.naturalOrder())));

        List<Map<String, Object>> options = new ArrayList<>();
        for (Inventory inv : sorted) {
            BigDecimal qty = inv.getQuantity() == null ? BigDecimal.ZERO : inv.getQuantity();
            BigDecimal locked = inv.getLockedQuantity() == null ? BigDecimal.ZERO : inv.getLockedQuantity();
            BigDecimal available = qty.subtract(locked);
            if (onlyAvailable && available.compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }

            Location loc = locMap.get(inv.getLocationId());
            Long itemStorageId = loc != null ? loc.getStorageId() : null;
            if (storageId != null && itemStorageId != null && !storageId.equals(itemStorageId)) {
                continue;
            }

            Material mat = matMap.get(inv.getMaterialId());
            Storage st = itemStorageId != null ? stMap.get(itemStorageId) : null;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("inventoryId", inv.getInventoryId());
            row.put("materialId", inv.getMaterialId());
            row.put("materialCode", mat != null ? mat.getMaterialCode() : null);
            row.put("materialName", mat != null ? mat.getMaterialName() : null);
            row.put("unit", mat != null ? mat.getUnit() : null);
            row.put("unitPrice", mat != null ? mat.getUnitPrice() : null);
            row.put("locationId", inv.getLocationId());
            row.put("locationCode", loc != null ? loc.getLocationCode() : null);
            row.put("locationName", loc != null ? loc.getLocationName() : null);
            row.put("storageId", itemStorageId);
            row.put("storageName", st != null ? st.getStorageName() : null);
            row.put("batchNo", inv.getBatchNo());
            row.put("quantity", qty);
            row.put("lockedQuantity", locked);
            row.put("availableQuantity", available);
            row.put("lastInboundTime", inv.getLastInboundTime());
            options.add(row);
        }
        return Result.success(options);
    }

    /**
     * 查询历史入库与库存中的原料批次选项（去重并附带物料ID/名称，供批次关系与追溯关联下拉选择）
     */
    @RequiresPermissions(value = {"inventory:stock:query", "inventory:trace:query"}, logical = Logical.OR)
    @GetMapping("/raw-batches")
    public Result<List<Map<String, Object>>> listRawBatches() {
        Map<String, Map<String, Object>> merged = new LinkedHashMap<>();
        Set<Long> matIds = new java.util.HashSet<>();

        if (inboundDetailMapper != null) {
            List<com.wms.entity.InboundDetail> inDetails = inboundDetailMapper.selectRecentWithBatch(200);
            if (inDetails != null) {
                for (com.wms.entity.InboundDetail d : inDetails) {
                    if (d.getBatchNo() != null && !d.getBatchNo().trim().isEmpty() && !merged.containsKey(d.getBatchNo())) {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("batchNo", d.getBatchNo());
                        item.put("materialId", d.getMaterialId());
                        item.put("quantity", d.getQuantity());
                        merged.put(d.getBatchNo(), item);
                        if (d.getMaterialId() != null) {
                            matIds.add(d.getMaterialId());
                        }
                    }
                }
            }
        }
        if (inventoryMapper != null) {
            List<Inventory> invs = inventoryMapper.selectList(new Inventory());
            if (invs != null) {
                for (Inventory inv : invs) {
                    if (inv.getBatchNo() != null && !inv.getBatchNo().trim().isEmpty() && !merged.containsKey(inv.getBatchNo())) {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("batchNo", inv.getBatchNo());
                        item.put("materialId", inv.getMaterialId());
                        item.put("quantity", inv.getQuantity());
                        merged.put(inv.getBatchNo(), item);
                        if (inv.getMaterialId() != null) {
                            matIds.add(inv.getMaterialId());
                        }
                    }
                }
            }
        }

        Map<Long, Material> matMap = basicDataCacheService != null && !matIds.isEmpty()
                ? basicDataCacheService.getMaterialMap(matIds) : Collections.emptyMap();
        for (Map<String, Object> item : merged.values()) {
            Long mId = (Long) item.get("materialId");
            Material mat = mId != null ? matMap.get(mId) : null;
            if (mat != null) {
                item.put("materialCode", mat.getMaterialCode());
                item.put("materialName", mat.getMaterialName());
            }
        }
        return Result.success(new ArrayList<>(merged.values()));
    }
}
