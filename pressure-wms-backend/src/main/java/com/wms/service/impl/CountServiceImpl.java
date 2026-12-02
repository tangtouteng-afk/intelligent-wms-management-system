package com.wms.service.impl;

import com.wms.dto.CountActualRequest;
import com.wms.common.exception.BusinessException;
import com.wms.entity.CountDetail;
import com.wms.entity.Inventory;
import com.wms.entity.InventoryCount;
import com.wms.enums.CountStatusEnum;
import com.wms.enums.ReviewStatusEnum;
import com.wms.mapper.CountDetailMapper;
import com.wms.mapper.InventoryCountMapper;
import com.wms.mapper.InventoryMapper;
import com.wms.service.CountService;
import com.wms.service.InventoryService;
import com.wms.util.IdGenerator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class CountServiceImpl implements CountService {

    private final InventoryCountMapper countMapper;
    private final CountDetailMapper countDetailMapper;
    private final InventoryMapper inventoryMapper;
    private final InventoryService inventoryService;
    private final com.wms.mapper.LocationMapper locationMapper;

    // ==================== 基础 CRUD ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCount(InventoryCount count, List<CountDetail> details) {
        validateCount(count, details);

        count.setCountNo(IdGenerator.generateCountNo());
        count.setStatus(CountStatusEnum.CREATED.getCode());
        if (count.getCountDate() == null) {
            count.setCountDate(java.time.LocalDate.now());
        }

        count.setTotalItems(details.size());
        count.setDiffItems(0);
        countMapper.insert(count);

        insertDetails(count, details);

        log.info("盘点单创建成功，盘点单号：{}，ID：{}", count.getCountNo(), count.getCountId());
        return count.getCountId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCount(InventoryCount count, List<CountDetail> details) {
        if (count == null || count.getCountId() == null) {
            throw new BusinessException("盘点单信息不能为空");
        }

        InventoryCount existCount = countMapper.selectByIdForUpdate(count.getCountId());
        if (existCount == null) {
            throw new BusinessException("盘点单不存在");
        }

        if (!CountStatusEnum.CREATED.getCode().equals(existCount.getStatus())) {
            throw new BusinessException("只有已创建状态的盘点单才能修改，当前状态：" + existCount.getStatus());
        }

        count.setCountNo(existCount.getCountNo());
        count.setStatus(CountStatusEnum.CREATED.getCode());

        count.setOperatorId(existCount.getOperatorId());
        if (count.getStorageId() == null) count.setStorageId(existCount.getStorageId());
        if (!count.getStorageId().equals(existCount.getStorageId()) && (details == null || details.isEmpty())) {
            throw new BusinessException("更改盘点仓库时须同时提交明细");
        }
        if (details != null && !details.isEmpty()) {
            validateCount(count, details);
            count.setTotalItems(details.size());
            count.setDiffItems(0);
        }
        countMapper.updateById(count);

        if (details != null && !details.isEmpty()) {
            List<CountDetail> oldDetails = countDetailMapper.selectByCountId(count.getCountId());
            for (CountDetail old : oldDetails) {
                countDetailMapper.deleteById(old.getDetailId());
            }

            insertDetails(count, details);
        }

        log.info("盘点单修改成功，盘点单号：{}", count.getCountNo());
    }

@Override
@Transactional(rollbackFor = Exception.class)
public void deleteCount(Long countId) {
    InventoryCount count = countMapper.selectByIdForUpdate(countId);
    if (count == null) {
        throw new BusinessException("盘点单不存在");
    }

    if (!CountStatusEnum.CREATED.getCode().equals(count.getStatus())) {
        throw new BusinessException("只有已创建状态的盘点单才能删除，当前状态：" + count.getStatus());
    }

    // 删除明细
    List<CountDetail> details = countDetailMapper.selectByCountId(countId);
    if (details != null && !details.isEmpty()) {
        for (CountDetail detail : details) {
            countDetailMapper.deleteById(detail.getDetailId());
        }
    }

    // 删除盘点单头
    int result = countMapper.deleteById(countId);
    if (result == 0) {
        throw new BusinessException("删除盘点单失败");
    }

    log.info("盘点单删除成功，盘点单号：{}", count.getCountNo());
}

    @Override
    public InventoryCount getCountDetail(Long countId) {
        InventoryCount count = countMapper.selectById(countId);
        if (count == null) {
            throw new BusinessException("盘点单不存在");
        }
        List<CountDetail> details = countDetailMapper.selectByCountId(countId);
        count.setDetails(details);
        return count;
    }

    @Override
    public List<InventoryCount> listPage(Integer pageNum, Integer pageSize,
                                         String countNo, String status,
                                         String countType, Long storageId) {
        int offset = (pageNum - 1) * pageSize;
        return countMapper.selectPage(offset, pageSize, countNo, status, countType, storageId);
    }

    @Override
    public int count(String countNo, String status, String countType, Long storageId) {
        return countMapper.count(countNo, status, countType, storageId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void cancelCount(Long countId, String reason) {
        InventoryCount count = countMapper.selectByIdForUpdate(countId);
        if (count == null) {
            throw new BusinessException("盘点单不存在");
        }

        String status = count.getStatus();

        if (!CountStatusEnum.CREATED.getCode().equals(status)
                && !CountStatusEnum.COUNTING.getCode().equals(status)) {
            throw new BusinessException("只有已创建或盘点中状态的盘点单才能作废，当前状态：" + status);
        }

        count.setStatus(CountStatusEnum.CANCELLED.getCode());

        if (reason != null && !reason.isEmpty()) {
            String oldRemark = count.getRemark();
            String cancelRemark = "【作废】" + reason;
            if (oldRemark != null && !oldRemark.isEmpty()) {
                count.setRemark(oldRemark + "；" + cancelRemark);
            } else {
                count.setRemark(cancelRemark);
            }
        }

        countMapper.updateById(count);

        log.info("盘点单作废成功，盘点单号：{}，原因：{}", count.getCountNo(), reason);
    }


    // ==================== 盘点操作 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void startCount(Long countId) {
        InventoryCount count = countMapper.selectByIdForUpdate(countId);
        if (count == null) {
            throw new BusinessException("盘点单不存在");
        }

        if (!CountStatusEnum.CREATED.getCode().equals(count.getStatus())) {
            throw new BusinessException("只有已创建状态的盘点单才能开始盘点，当前状态：" + count.getStatus());
        }

        count.setStatus(CountStatusEnum.COUNTING.getCode());
        countMapper.updateById(count);

        log.info("盘点单开始盘点，盘点单号：{}", count.getCountNo());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void inputActualQuantities(Long countId, List<CountActualRequest> actualList) {
        InventoryCount count = countMapper.selectByIdForUpdate(countId);
        if (count == null) {
            throw new BusinessException("盘点单不存在");
        }

        if (!CountStatusEnum.CREATED.getCode().equals(count.getStatus())
                && !CountStatusEnum.COUNTING.getCode().equals(count.getStatus())) {
            throw new BusinessException("只有已创建或盘点中状态的盘点单才能录入实际数量，当前状态：" + count.getStatus());
        }

        if (actualList == null || actualList.isEmpty()) {
            throw new BusinessException("盘点数据不能为空");
        }

        for (CountActualRequest actual : actualList) {
            if (actual == null || actual.getDetailId() == null || actual.getActualQuantity() == null
                    || actual.getActualQuantity().signum() < 0 || actual.getActualQuantity().stripTrailingZeros().scale() > 2) {
                throw new BusinessException("实盘数量须为非负数，最多两位小数");
            }
            Long detailId = actual.getDetailId();
            BigDecimal actualQty = actual.getActualQuantity();
            String remark = actual.getRemark();

            CountDetail detail = countDetailMapper.selectById(detailId);
            if (detail == null) {
                throw new BusinessException("盘点明细不存在，ID：" + detailId);
            }
            if (detail.getCountId() == null || !detail.getCountId().equals(countId)) {
                throw new BusinessException("盘点明细不属于该盘点单");
            }

            BigDecimal systemQty = currentQuantity(detail);
            detail.setSystemQuantity(systemQty);
            BigDecimal diffQty = actualQty.subtract(systemQty);

            detail.setActualQuantity(actualQty);
            detail.setDiffQuantity(diffQty);

            if (remark != null) {
                detail.setDiffReason(remark);
            }

            countDetailMapper.updateById(detail);
        }

        int diffCount = (int) countDetailMapper.selectByCountId(countId).stream()
                .filter(d -> d.getDiffQuantity() != null && d.getDiffQuantity().signum() != 0).count();
        count.setDiffItems(diffCount);
        if (CountStatusEnum.CREATED.getCode().equals(count.getStatus())) {
            count.setStatus(CountStatusEnum.COUNTING.getCode());
        }
        countMapper.updateById(count);

        log.info("盘点单录入实际数量完成，盘点单号：{}，差异项数：{}", count.getCountNo(), diffCount);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reviewCount(Long countId, String reviewStatus, String diffReason) {
        if (!ReviewStatusEnum.PASS.getCode().equals(reviewStatus) && !ReviewStatusEnum.FAIL.getCode().equals(reviewStatus)) {
            throw new BusinessException("审核结论须为通过或驳回");
        }
        finishCount(countId, reviewStatus, diffReason);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void completeCount(Long countId) {
        finishCount(countId, null, null);
    }

    private void finishCount(Long countId, String decision, String reason) {
        InventoryCount count = countMapper.selectByIdForUpdate(countId);
        if (count == null || !CountStatusEnum.COUNTING.getCode().equals(count.getStatus())) {
            throw new BusinessException("只有盘点中的单据才能完成");
        }
        List<CountDetail> details = countDetailMapper.selectByCountId(countId);
        if (details.isEmpty()) throw new BusinessException("盘点单没有明细");
        Long reviewer = com.wms.util.ShiroUtils.getCurrentUserId();
        for (CountDetail detail : details) {
            if (detail.getActualQuantity() == null || detail.getDiffQuantity() == null) {
                throw new BusinessException("请先录入全部明细的实盘数量");
            }
            boolean hasDiff = detail.getDiffQuantity().signum() != 0;
            if (hasDiff && decision == null) throw new BusinessException("存在盘点差异，请先审核差异");
            if (hasDiff && ReviewStatusEnum.PASS.getCode().equals(decision)) {
                if (currentQuantity(detail).compareTo(detail.getSystemQuantity()) != 0) {
                    throw new BusinessException("录入后账面数量已变化，请重新盘点并录入该明细");
                }
                inventoryService.adjustStockByUniqueKey(detail.getMaterialId(), detail.getLocationId(), detail.getBatchNo(),
                        detail.getDiffQuantity(), "COUNT", countId, reviewer, reason);
            }
            detail.setReviewStatus(hasDiff ? decision : ReviewStatusEnum.PASS.getCode());
            if (hasDiff && reason != null) detail.setDiffReason(reason);
            countDetailMapper.updateById(detail);
        }
        count.setCounterId(reviewer);
        count.setStatus(CountStatusEnum.COMPLETED.getCode());
        countMapper.updateById(count);
    }

    private BigDecimal currentQuantity(CountDetail detail) {
        Inventory row = inventoryMapper.selectByUniqueKeyForUpdate(detail.getMaterialId(), detail.getLocationId(), detail.getBatchNo());
        return row == null ? BigDecimal.ZERO : row.getQuantity();
    }

    private void insertDetails(InventoryCount count, List<CountDetail> details) {
        for (CountDetail detail : details) {
            detail.setCountId(count.getCountId());
            detail.setSystemQuantity(currentQuantity(detail));
            detail.setActualQuantity(null);
            detail.setDiffQuantity(null);
            detail.setReviewStatus(ReviewStatusEnum.PENDING.getCode());
            countDetailMapper.insert(detail);
        }
    }

    // ==================== 关联功能 ====================

    @Override
    public int countByStorageId(Long storageId) {
        return countMapper.countByStorageId(storageId);
    }

    @Override
    public Map<String, Long> countByStatus() {
        List<InventoryCount> allCounts = countMapper.selectAll();
        return allCounts.stream()
                .collect(Collectors.groupingBy(InventoryCount::getStatus, Collectors.counting()));
    }


    // ==================== 私有方法 ====================

    private void validateCount(InventoryCount count, List<CountDetail> details) {
        if (count == null) {
            throw new BusinessException("盘点单信息不能为空");
        }
        if (details == null || details.isEmpty()) {
            throw new BusinessException("盘点明细不能为空");
        }
        if (count.getStorageId() == null) {
            throw new BusinessException("盘点仓库不能为空");
        }
        if (count.getOperatorId() == null) {
            throw new BusinessException("盘点人不能为空");
        }
        java.util.Set<Long> locations = locationMapper.activeIdsInStorage(count.getStorageId());
        java.util.Set<List<?>> keys = new java.util.HashSet<>();
        for (CountDetail detail : details) {
            if (detail.getMaterialId() == null) {
                throw new BusinessException("物料ID不能为空");
            }
            if (!locations.contains(detail.getLocationId())) {
                throw new BusinessException("盘点库位须属于所选仓库且已启用");
            }
            String batch = detail.getBatchNo() == null ? "" : detail.getBatchNo().trim();
            detail.setBatchNo(batch);
            if (!keys.add(List.of(detail.getMaterialId(), detail.getLocationId(), batch))) {
                throw new BusinessException("同一物料、库位和批次只能盘点一次");
            }
        }
    }
}
