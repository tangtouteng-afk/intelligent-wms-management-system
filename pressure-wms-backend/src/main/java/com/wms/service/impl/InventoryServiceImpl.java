package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.InventoryQueryRequest;
import com.wms.dto.InventoryResponse;
import com.wms.dto.InventoryTransactionResponse;
import com.wms.dto.InventoryWarning;
import com.wms.dto.InventoryWarningConfigRequest;
import com.wms.dto.InventoryWarningConfigResponse;
import com.wms.entity.Inventory;
import com.wms.entity.InventoryTransaction;
import com.wms.enums.TransactionTypeEnum;
import com.wms.mapper.InventoryMapper;
import com.wms.mapper.InventoryTransactionMapper;
import com.wms.mapper.InventoryWarningConfigMapper;
import com.wms.service.BasicDataCacheService;
import com.wms.service.InventoryService;
import com.wms.service.inventory.InventoryQuerySupport;
import com.wms.service.inventory.InventoryWarningSupport;
import lombok.extern.log4j.Log4j2;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 库存管理 Service 实现类：
 * <ul>
 *   <li>全部写操作采用数据库行级条件更新（CAS），根治高并发超卖与丢失更新；</li>
 *   <li>列表组装与预警计算分别委托给 {@link InventoryQuerySupport} 与 {@link InventoryWarningSupport}。</li>
 * </ul>
 */
@Log4j2
@Service
public class InventoryServiceImpl implements InventoryService {

    private final InventoryMapper inventoryMapper;
    private final InventoryTransactionMapper inventoryTransactionMapper;
    private final BasicDataCacheService basicDataCacheService;
    private final InventoryQuerySupport queries;
    private final InventoryWarningSupport warnings;

    public InventoryServiceImpl(InventoryMapper inventoryMapper,
                                InventoryTransactionMapper inventoryTransactionMapper,
                                InventoryWarningConfigMapper inventoryWarningConfigMapper,
                                BasicDataCacheService basicDataCacheService) {
        this.inventoryMapper = inventoryMapper;
        this.inventoryTransactionMapper = inventoryTransactionMapper;
        this.basicDataCacheService = basicDataCacheService;
        this.queries = new InventoryQuerySupport(inventoryMapper, inventoryTransactionMapper, basicDataCacheService);
        this.warnings = new InventoryWarningSupport(inventoryMapper, inventoryWarningConfigMapper, basicDataCacheService);
    }

    @Override
    public PageResult<InventoryResponse> list(InventoryQueryRequest request, int page, int size) {
        return queries.list(request, page, size);
    }

    @Override
    public InventoryResponse getById(Long id) {
        return queries.getById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void inbound(Long materialId, Long locationId, String batchNo, BigDecimal quantity,
                        String referenceType, Long referenceId, Long operatorId) {
        log.info("入库操作：物料ID={}, 库位ID={}, 批次号={}, 数量={}",
                materialId, locationId, batchNo, quantity);
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("入库数量必须大于0");
        }
        requireMaterialAndLocation(materialId, locationId);

        Inventory inventory = inventoryMapper.selectByUniqueKey(materialId, locationId, batchNo);
        if (inventory == null) {
            Inventory created = new Inventory();
            created.setMaterialId(materialId);
            created.setLocationId(locationId);
            created.setBatchNo(batchNo);
            created.setQuantity(quantity);
            created.setLockedQuantity(BigDecimal.ZERO);
            created.setLastInboundTime(LocalDateTime.now());
            try {
                inventoryMapper.insert(created);
                saveTransaction(materialId, locationId, batchNo, TransactionTypeEnum.IN.getCode(),
                        quantity, BigDecimal.ZERO, quantity, referenceType,
                        safeRefId(referenceId), safeOperatorId(operatorId), null);
                return;
            } catch (DuplicateKeyException dup) {
                log.info("并发首次入库命中唯一约束，转为原子累加：materialId={}, locationId={}, batchNo={}",
                        materialId, locationId, batchNo);
                inventory = inventoryMapper.selectByUniqueKeyForUpdate(materialId, locationId, batchNo);
                if (inventory == null) {
                    throw new BusinessException("入库并发写入失败，请重试");
                }
            }
        }

        int rows = inventoryMapper.adjustQuantitySafely(inventory.getInventoryId(), quantity, 1);
        if (rows == 0) {
            throw new BusinessException("入库并发更新失败，请重试");
        }
        Inventory latest = inventoryMapper.selectById(inventory.getInventoryId());
        BigDecimal afterQty = latest != null ? latest.getQuantity() : inventory.getQuantity().add(quantity);
        BigDecimal beforeQty = afterQty.subtract(quantity);

        saveTransaction(materialId, locationId, batchNo, TransactionTypeEnum.IN.getCode(),
                quantity, beforeQty, afterQty, referenceType,
                safeRefId(referenceId), safeOperatorId(operatorId), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void outbound(Long materialId, Long locationId, String batchNo, BigDecimal quantity,
                         String referenceType, Long referenceId, Long operatorId) {
        log.info("出库操作：物料ID={}, 库位ID={}, 批次号={}, 数量={}",
                materialId, locationId, batchNo, quantity);
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("出库数量必须大于0");
        }
        requireMaterialAndLocation(materialId, locationId);

        Inventory inventory = inventoryMapper.selectByUniqueKey(materialId, locationId, batchNo);
        if (inventory == null) {
            throw new BusinessException("库存不足");
        }

        int rows = inventoryMapper.deductAvailableQuantity(inventory.getInventoryId(), quantity);
        if (rows == 0) {
            Inventory current = inventoryMapper.selectById(inventory.getInventoryId());
            BigDecimal available = current == null ? BigDecimal.ZERO
                    : safeQty(current.getQuantity()).subtract(safeQty(current.getLockedQuantity()));
            throw new BusinessException("库存不足，当前可用库存：" + available);
        }

        Inventory latest = inventoryMapper.selectById(inventory.getInventoryId());
        BigDecimal afterQty = latest != null ? latest.getQuantity() : inventory.getQuantity().subtract(quantity);
        BigDecimal beforeQty = afterQty.add(quantity);

        saveTransaction(materialId, locationId, batchNo, TransactionTypeEnum.OUT.getCode(),
                quantity.negate(), beforeQty, afterQty, referenceType,
                safeRefId(referenceId), safeOperatorId(operatorId), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void lockStock(Long materialId, Long locationId, String batchNo, BigDecimal quantity,
                          Long operatorId, String referenceType, Long referenceId) {
        log.info("锁定库存：物料ID={}, 库位ID={}, 批次号={}, 数量={}",
                materialId, locationId, batchNo, quantity);
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("锁定数量必须大于0");
        }

        Inventory inventory = inventoryMapper.selectByUniqueKey(materialId, locationId, batchNo);
        if (inventory == null) {
            throw new BusinessException("库存不足");
        }

        int rows = inventoryMapper.lockAvailableQuantity(inventory.getInventoryId(), quantity);
        if (rows == 0) {
            Inventory current = inventoryMapper.selectById(inventory.getInventoryId());
            BigDecimal available = current == null ? BigDecimal.ZERO
                    : safeQty(current.getQuantity()).subtract(safeQty(current.getLockedQuantity()));
            throw new BusinessException("库存不足，当前可用库存：" + available);
        }

        Inventory latest = inventoryMapper.selectById(inventory.getInventoryId());
        BigDecimal currentQuantity = latest != null ? latest.getQuantity() : inventory.getQuantity();
        saveTransaction(materialId, locationId, batchNo, TransactionTypeEnum.LOCK.getCode(),
                quantity, currentQuantity, currentQuantity, referenceType,
                safeRefId(referenceId), safeOperatorId(operatorId), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unlockStock(Long materialId, Long locationId, String batchNo, BigDecimal quantity,
                            Long operatorId, String referenceType, Long referenceId) {
        log.info("解锁库存：物料ID={}, 库位ID={}, 批次号={}, 数量={}",
                materialId, locationId, batchNo, quantity);
        if (quantity == null || quantity.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("解锁数量必须大于0");
        }

        Inventory inventory = inventoryMapper.selectByUniqueKey(materialId, locationId, batchNo);
        if (inventory == null) {
            throw new BusinessException("库存记录不存在");
        }

        int rows = inventoryMapper.unlockQuantity(inventory.getInventoryId(), quantity);
        if (rows == 0) {
            throw new BusinessException("锁定库存不足");
        }

        Inventory latest = inventoryMapper.selectById(inventory.getInventoryId());
        BigDecimal currentQuantity = latest != null ? latest.getQuantity() : inventory.getQuantity();
        saveTransaction(materialId, locationId, batchNo, TransactionTypeEnum.UNLOCK.getCode(),
                quantity.negate(), currentQuantity, currentQuantity, referenceType,
                safeRefId(referenceId), safeOperatorId(operatorId), null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void consumeLockedStock(Long materialId, Long locationId, String batchNo,
                                   BigDecimal plannedQuantity, BigDecimal actualQuantity,
                                   Long operatorId, String referenceType, Long referenceId) {
        BigDecimal planned = safeQty(plannedQuantity);
        BigDecimal actual = safeQty(actualQuantity);
        if (planned.compareTo(BigDecimal.ZERO) < 0 || actual.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("领料计划数量与实际数量不能小于0");
        }
        if (actual.compareTo(BigDecimal.ZERO) == 0) {
            if (planned.compareTo(BigDecimal.ZERO) > 0) {
                unlockStock(materialId, locationId, batchNo, planned, operatorId, referenceType, referenceId);
            }
            return;
        }

        Inventory inventory = inventoryMapper.selectByUniqueKey(materialId, locationId, batchNo);
        if (inventory == null) {
            throw new BusinessException("库存记录不存在");
        }

        int rows = inventoryMapper.consumeLockedQuantity(inventory.getInventoryId(), planned, actual);
        if (rows == 0) {
            throw new BusinessException("物料库存或锁定库存不足，无法完成实发扣减");
        }

        Inventory latest = inventoryMapper.selectById(inventory.getInventoryId());
        BigDecimal afterQty = latest != null ? latest.getQuantity() : inventory.getQuantity().subtract(actual);
        BigDecimal beforeQty = afterQty.add(actual);
        Long opId = safeOperatorId(operatorId);
        Long refId = safeRefId(referenceId);

        if (planned.compareTo(BigDecimal.ZERO) > 0) {
            saveTransaction(materialId, locationId, batchNo, TransactionTypeEnum.UNLOCK.getCode(),
                    planned.negate(), beforeQty, beforeQty, referenceType, refId, opId, "领料完结释放锁定");
        }
        saveTransaction(materialId, locationId, batchNo, TransactionTypeEnum.OUT.getCode(),
                actual.negate(), beforeQty, afterQty, referenceType, refId, opId, "领料完结实发出库");
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adjustStock(Long id, BigDecimal quantity, String remark, Long operatorId, Long referenceId) {
        log.info("库存调整：ID={}, 调整数量={}", id, quantity);
        if (quantity == null) {
            throw new BusinessException("调整数量不能为空");
        }

        Inventory inventory = inventoryMapper.selectById(id);
        if (inventory == null) {
            throw new BusinessException("库存记录不存在");
        }

        int rows = inventoryMapper.adjustQuantitySafely(id, quantity, 0);
        if (rows == 0) {
            throw new BusinessException("库存调整失败：调整后总库存不能低于当前已锁定数量");
        }

        Inventory latest = inventoryMapper.selectById(id);
        BigDecimal afterQuantity = latest != null ? latest.getQuantity() : inventory.getQuantity().add(quantity);
        BigDecimal beforeQuantity = afterQuantity.subtract(quantity);

        saveTransaction(inventory.getMaterialId(), inventory.getLocationId(), inventory.getBatchNo(),
                TransactionTypeEnum.ADJUST.getCode(), quantity, beforeQuantity, afterQuantity,
                "ADJUST", safeRefId(referenceId), safeOperatorId(operatorId), remark);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void adjustStockByUniqueKey(Long materialId, Long locationId, String batchNo,
                                       BigDecimal delta, String referenceType, Long referenceId,
                                       Long operatorId, String remark) {
        if (delta == null || delta.compareTo(BigDecimal.ZERO) == 0) {
            return;
        }
        Inventory inventory = inventoryMapper.selectByUniqueKey(materialId, locationId, batchNo);
        if (inventory == null) {
            if (delta.compareTo(BigDecimal.ZERO) < 0) {
                throw new BusinessException("库存记录不存在，无法调减库存");
            }
            Inventory created = new Inventory();
            created.setMaterialId(materialId);
            created.setLocationId(locationId);
            created.setBatchNo(batchNo);
            created.setQuantity(delta);
            created.setLockedQuantity(BigDecimal.ZERO);
            try {
                inventoryMapper.insert(created);
                saveTransaction(materialId, locationId, batchNo, TransactionTypeEnum.ADJUST.getCode(),
                        delta, BigDecimal.ZERO, delta, referenceType,
                        safeRefId(referenceId), safeOperatorId(operatorId), remark);
                return;
            } catch (DuplicateKeyException dup) {
                inventory = inventoryMapper.selectByUniqueKeyForUpdate(materialId, locationId, batchNo);
                if (inventory == null) {
                    throw new BusinessException("库存并发调整失败，请重试");
                }
            }
        }

        int rows = inventoryMapper.adjustQuantitySafely(inventory.getInventoryId(), delta, 0);
        if (rows == 0) {
            throw new BusinessException("盘点/调整失败：变更后库存不能低于已锁定库存");
        }
        Inventory latest = inventoryMapper.selectById(inventory.getInventoryId());
        BigDecimal afterQty = latest != null ? latest.getQuantity() : inventory.getQuantity().add(delta);
        BigDecimal beforeQty = afterQty.subtract(delta);

        saveTransaction(materialId, locationId, batchNo, TransactionTypeEnum.ADJUST.getCode(),
                delta, beforeQty, afterQty, referenceType,
                safeRefId(referenceId), safeOperatorId(operatorId), remark);
    }

    @Override
    public PageResult<InventoryTransactionResponse> listTransactions(InventoryQueryRequest request, int page, int size) {
        return queries.listTransactions(request, page, size);
    }

    @Override
    public List<InventoryWarningConfigResponse> listWarningConfigs() {
        return warnings.listWarningConfigs();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveWarningConfig(InventoryWarningConfigRequest request) {
        warnings.saveWarningConfig(request);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateWarningConfig(InventoryWarningConfigRequest request) {
        warnings.updateWarningConfig(request);
    }

    @Override
    public List<InventoryResponse> checkWarnings() {
        return queries.checkWarnings();
    }

    @Override
    public List<InventoryWarning> getInventoryWarnings() {
        return warnings.getInventoryWarnings();
    }

    private void requireMaterialAndLocation(Long materialId, Long locationId) {
        if (basicDataCacheService.getMaterial(materialId) == null) {
            throw new BusinessException("物料不存在");
        }
        if (basicDataCacheService.getLocation(locationId) == null) {
            throw new BusinessException("库位不存在");
        }
    }

    private static BigDecimal safeQty(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private static Long safeRefId(Long referenceId) {
        return referenceId == null ? 0L : referenceId;
    }

    private static Long safeOperatorId(Long operatorId) {
        return operatorId == null ? 1L : operatorId;
    }

    private void saveTransaction(Long materialId, Long locationId, String batchNo,
                                 String transactionType, BigDecimal quantity,
                                 BigDecimal beforeQuantity, BigDecimal afterQuantity,
                                 String referenceType, Long referenceId,
                                 Long operatorId, String remark) {
        InventoryTransaction transaction = new InventoryTransaction();
        transaction.setMaterialId(materialId);
        transaction.setLocationId(locationId);
        transaction.setBatchNo(batchNo);
        transaction.setTransactionType(transactionType);
        transaction.setQuantity(quantity);
        transaction.setBeforeQuantity(beforeQuantity);
        transaction.setAfterQuantity(afterQuantity);
        transaction.setReferenceType(referenceType);
        transaction.setReferenceId(referenceId);
        transaction.setOperatorId(operatorId);
        transaction.setTransactionTime(LocalDateTime.now());
        transaction.setRemark(remark);
        inventoryTransactionMapper.insert(transaction);
    }
}
