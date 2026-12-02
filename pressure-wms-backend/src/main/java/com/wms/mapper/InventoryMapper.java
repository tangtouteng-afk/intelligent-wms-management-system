package com.wms.mapper;

import com.wms.dto.InventoryQueryRequest;
import com.wms.entity.Inventory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 实时库存 Mapper 接口
 */
@Mapper
public interface InventoryMapper {

    int insert(Inventory inventory);

    int updateById(Inventory inventory);

    Inventory selectById(@Param("id") Long id);

    Inventory selectByUniqueKeyForUpdate(@Param("materialId") Long materialId, @Param("locationId") Long locationId,
                                         @Param("batchNo") String batchNo);

    List<Inventory> selectByMaterialLocationBatch(@Param("materialId") Long materialId,
                                                  @Param("locationId") Long locationId,
                                                  @Param("batchNo") String batchNo);

    Inventory selectByUniqueKey(@Param("materialId") Long materialId,
                                @Param("locationId") Long locationId,
                                @Param("batchNo") String batchNo);

    List<Inventory> selectList(@Param("condition") Inventory condition);

    List<Inventory> selectPage(@Param("offset") int offset,
                               @Param("limit") int limit,
                               @Param("request") InventoryQueryRequest request);

    BigDecimal sumQuantityByMaterialId(@Param("materialId") Long materialId);

    List<Map<String, Object>> sumQuantityByMaterialIds(@Param("materialIds") Collection<Long> materialIds);

    BigDecimal sumLockedQuantityByMaterialId(@Param("materialId") Long materialId);

    Long count(@Param("request") InventoryQueryRequest request);

    /**
     * 原子条件扣减可用库存（防并发超卖）：要求 (quantity - locked_quantity) >= quantity
     */
    int deductAvailableQuantity(@Param("inventoryId") Long inventoryId,
                                @Param("quantity") BigDecimal quantity);

    /**
     * 原子条件锁定库存（防并发超锁）：要求 (quantity - locked_quantity) >= quantity
     */
    int lockAvailableQuantity(@Param("inventoryId") Long inventoryId,
                              @Param("quantity") BigDecimal quantity);

    /**
     * 原子条件释放锁定库存：要求 locked_quantity >= quantity
     */
    int unlockQuantity(@Param("inventoryId") Long inventoryId,
                       @Param("quantity") BigDecimal quantity);

    /**
     * 领料完结专用原子操作：同时释放计划锁定量 plannedQty 并实扣实际出库量 actualQty
     */
    int consumeLockedQuantity(@Param("inventoryId") Long inventoryId,
                              @Param("plannedQty") BigDecimal plannedQty,
                              @Param("actualQty") BigDecimal actualQty);

    /**
     * 原子安全增减库存（入库累加 / 盘点调整 / 手工调整）：保证变更后总库存 >= 已锁定库存
     */
    int adjustQuantitySafely(@Param("inventoryId") Long inventoryId,
                             @Param("delta") BigDecimal delta,
                             @Param("inbound") int inbound);
}
