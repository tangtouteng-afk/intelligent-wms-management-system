package com.wms.service.impl;

import com.wms.common.PageResult;
import com.wms.common.exception.BusinessException;
import com.wms.dto.ErpSyncLogRequest;
import com.wms.dto.MesSyncLogRequest;
import com.wms.dto.ProductQcRequest;
import com.wms.dto.ProductRequest;
import com.wms.dto.ProductResponse;
import com.wms.entity.ErpSyncLog;
import com.wms.entity.FinishProduct;
import com.wms.entity.Material;
import com.wms.entity.MesSyncLog;
import com.wms.entity.ProductQcRecord;
import com.wms.entity.User;
import com.wms.mapper.ErpSyncLogMapper;
import com.wms.mapper.FinishProductMapper;
import com.wms.mapper.MesSyncLogMapper;
import com.wms.mapper.ProductQcRecordMapper;
import com.wms.mapper.UserMapper;
import com.wms.service.BasicDataCacheService;
import com.wms.service.ProductService;
import com.wms.service.TraceService;
import com.wms.util.IdGenerator;
import com.wms.util.ShiroUtils;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Log4j2
@Service
public class ProductServiceImpl implements ProductService {

    private final FinishProductMapper finishProductMapper;
    private final ProductQcRecordMapper productQcRecordMapper;
    private final ErpSyncLogMapper erpSyncLogMapper;
    private final MesSyncLogMapper mesSyncLogMapper;
    private final UserMapper userMapper;
    private final BasicDataCacheService basicDataCacheService;

    @Autowired(required = false)
    private TraceService traceService;

    @Autowired
    public ProductServiceImpl(FinishProductMapper finishProductMapper,
                              ProductQcRecordMapper productQcRecordMapper,
                              ErpSyncLogMapper erpSyncLogMapper,
                              MesSyncLogMapper mesSyncLogMapper,
                              UserMapper userMapper,
                              BasicDataCacheService basicDataCacheService) {
        this.finishProductMapper = finishProductMapper;
        this.productQcRecordMapper = productQcRecordMapper;
        this.erpSyncLogMapper = erpSyncLogMapper;
        this.mesSyncLogMapper = mesSyncLogMapper;
        this.userMapper = userMapper;
        this.basicDataCacheService = basicDataCacheService;
    }

    // ==================== 成品管理 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductResponse create(ProductRequest request) {
        Material material = basicDataCacheService.getMaterial(request.getMaterialId());
        if (material == null) {
            throw new BusinessException("物料不存在");
        }

        if (request.getSerialNo() == null || request.getSerialNo().trim().isEmpty()) {
            request.setSerialNo(IdGenerator.generateSerialNo());
        } else {
            request.setSerialNo(request.getSerialNo().trim());
        }
        if (request.getProductionBatchNo() == null || request.getProductionBatchNo().trim().isEmpty()) {
            request.setProductionBatchNo(IdGenerator.generateProductBatchNo());
        } else {
            request.setProductionBatchNo(request.getProductionBatchNo().trim());
        }
        if (request.getProductionDate() == null) {
            request.setProductionDate(LocalDate.now());
        }
        if (request.getThreadSpec() == null || request.getThreadSpec().trim().isEmpty()) {
            request.setThreadSpec("M20");
        }
        if (request.getRangeMin() == null) {
            request.setRangeMin(BigDecimal.ZERO);
        }
        if (request.getRangeMax() == null) {
            request.setRangeMax(new BigDecimal("1.6"));
        }
        if (request.getAccuracyClass() == null) {
            request.setAccuracyClass(new BigDecimal("1.6"));
        }

        log.info("创建成品，序列号：{}，生产批次：{}", request.getSerialNo(), request.getProductionBatchNo());

        FinishProduct exist = finishProductMapper.selectBySerialNo(request.getSerialNo());
        if (exist != null) {
            throw new BusinessException("序列号已存在");
        }

        FinishProduct entity = new FinishProduct();
        BeanUtils.copyProperties(request, entity);
        entity.setStatus("REGISTERED");
        finishProductMapper.insert(entity);

        if (traceService != null) {
            traceService.syncOnProductCreated(entity, request.getPickId(), request.getWorkOrderNo());
        }

        return assembleResponses(Collections.singletonList(entity)).get(0);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void update(ProductRequest request) {
        log.info("更新成品，ID：{}", request.getProductId());

        FinishProduct exist = finishProductMapper.selectByIdForUpdate(request.getProductId());
        if (exist == null) {
            throw new BusinessException("成品不存在");
        }

        boolean bound = exist.getInboundDetailId() != null || !"REGISTERED".equals(exist.getStatus());
        if (bound && ((request.getMaterialId() != null && !request.getMaterialId().equals(exist.getMaterialId()))
                || (request.getSerialNo() != null && !request.getSerialNo().equals(exist.getSerialNo()))
                || (request.getProductionBatchNo() != null && !request.getProductionBatchNo().equals(exist.getProductionBatchNo())))) {
            throw new BusinessException("关联入库后的成品不能更改物料、批次或序列号");
        }
        if (request.getMaterialId() != null) exist.setMaterialId(request.getMaterialId());
        if (request.getSerialNo() != null) exist.setSerialNo(request.getSerialNo());
        if (request.getProductionBatchNo() != null) exist.setProductionBatchNo(request.getProductionBatchNo());
        if (request.getProductionDate() != null) exist.setProductionDate(request.getProductionDate());
        if (request.getThreadSpec() != null) exist.setThreadSpec(request.getThreadSpec());
        if (request.getRangeMin() != null) exist.setRangeMin(request.getRangeMin());
        if (request.getRangeMax() != null) exist.setRangeMax(request.getRangeMax());
        if (request.getAccuracyClass() != null) exist.setAccuracyClass(request.getAccuracyClass());
        finishProductMapper.updateById(exist);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        log.info("删除成品，ID：{}", id);

        FinishProduct exist = finishProductMapper.selectByIdForUpdate(id);
        if (exist == null) {
            throw new BusinessException("成品不存在");
        }
        if (!"REGISTERED".equals(exist.getStatus()) || exist.getInboundDetailId() != null) {
            throw new BusinessException("只能删除尚未关联入库单的成品档案");
        }
        finishProductMapper.deleteById(id);
    }

    @Override
    public ProductResponse getById(Long id) {
        FinishProduct entity = finishProductMapper.selectById(id);
        if (entity == null) {
            throw new BusinessException("成品不存在");
        }
        return assembleResponses(Collections.singletonList(entity)).get(0);
    }

    @Override
    public ProductResponse getBySerialNo(String serialNo) {
        FinishProduct entity = finishProductMapper.selectBySerialNo(serialNo);
        if (entity == null) {
            throw new BusinessException("成品不存在");
        }
        return assembleResponses(Collections.singletonList(entity)).get(0);
    }

    @Override
    public PageResult<ProductResponse> page(Integer pageNum, Integer pageSize, String serialNo, String status, String qcResult, Long materialId, String productionBatchNo) {
        int safePage = pageNum == null || pageNum < 1 ? 1 : pageNum;
        int safeSize = pageSize == null || pageSize < 1 ? 10 : pageSize;
        int offset = (safePage - 1) * safeSize;
        List<FinishProduct> list = finishProductMapper.selectPage(offset, safeSize, serialNo, status, qcResult, materialId, productionBatchNo);
        Long total = finishProductMapper.count(serialNo, status, qcResult, materialId, productionBatchNo);
        if (list == null || list.isEmpty()) {
            return PageResult.of(total == null ? 0L : total, Collections.emptyList(), safePage, safeSize);
        }

        return PageResult.of(total == null ? 0L : total, assembleResponses(list), safePage, safeSize);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void changeStatus(Long id, String status) {
        log.info("修改成品状态，ID：{}，状态：{}", id, status);

        FinishProduct exist = finishProductMapper.selectById(id);
        if (exist == null) {
            throw new BusinessException("成品不存在");
        }
        if (!Objects.equals(status, exist.getStatus())) {
            throw new BusinessException("成品状态随入库、出库或质检单据更新");
        }
    }

    // ==================== 成品质检 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ProductResponse qc(ProductQcRequest request) {
        log.info("成品质检，产品ID：{}", request.getProductId());

        FinishProduct product = finishProductMapper.selectByIdForUpdate(request.getProductId());
        if (product == null) {
            throw new BusinessException("成品不存在");
        }

        Long staffId = ShiroUtils.getCurrentUserId();
        if (staffId == null) {
            throw new BusinessException("未取得当前质检员身份");
        }
        request.setQcStaffId(staffId);

        if (!"PASS".equals(request.getQcResult()) && !"FAIL".equals(request.getQcResult())) {
            throw new BusinessException("成品质检结果须为合格或不合格");
        }

        ProductQcRecord record = new ProductQcRecord();
        BeanUtils.copyProperties(request, record);
        BigDecimal deviation = record.getDeviation();
        if (deviation != null && (deviation.abs().compareTo(new BigDecimal("99.999")) > 0
                || deviation.stripTrailingZeros().scale() > 3)) {
            throw new BusinessException("误差值须在 -99.999 至 99.999 之间，最多保留三位小数");
        }
        record.setQcNo(IdGenerator.generateProductQcNo());
        record.setQcDate(LocalDateTime.now());
        productQcRecordMapper.insert(record);

        product.setQcResult(request.getQcResult());
        product.setQcDate(LocalDateTime.now());
        product.setQcStaffId(staffId);

        if ("FAIL".equals(request.getQcResult()) && "IN_STOCK".equals(product.getStatus())) {
            product.setStatus("QC_FAIL");
        } else if ("PASS".equals(request.getQcResult()) && "QC_FAIL".equals(product.getStatus())) {
            product.setStatus("IN_STOCK");
        }
        finishProductMapper.updateById(product);

        if (traceService != null) {
            traceService.syncOnProductQc(product.getProductId(), record.getQcNo());
        }

        return assembleResponses(Collections.singletonList(product)).get(0);
    }

    @Override
    public List<ProductQcRecord> getQcRecords(Long productId) {
        return productQcRecordMapper.selectByProductId(productId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteQcRecord(Long qcId) {
        log.info("删除质检记录，ID：{}", qcId);

        ProductQcRecord record = productQcRecordMapper.selectById(qcId);
        if (record == null) {
            throw new BusinessException("质检记录不存在");
        }

        throw new BusinessException("质检记录须保留用于追溯，不可删除；请新增复检记录纠正结论");
    }

    // ==================== ERP同步日志 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createErpLog(ErpSyncLogRequest request) {
        ErpSyncLog logEntity = new ErpSyncLog();
        BeanUtils.copyProperties(request, logEntity);
        logEntity.setSyncStatus("PENDING");
        erpSyncLogMapper.insert(logEntity);
        return logEntity.getLogId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateErpLogStatus(Long id, String syncStatus, String responseData, String errorMessage) {
        erpSyncLogMapper.updateSyncStatus(id, syncStatus, responseData, errorMessage);
    }

    @Override
    public PageResult<ErpSyncLog> pageErpLogs(Integer pageNum, Integer pageSize, String syncType, String syncDirection, String syncStatus, String referenceNo) {
        int offset = (pageNum - 1) * pageSize;
        List<ErpSyncLog> list = erpSyncLogMapper.selectPage(offset, pageSize, syncType, syncDirection, syncStatus, referenceNo);
        Long total = erpSyncLogMapper.count(syncType, syncDirection, syncStatus, referenceNo);
        return PageResult.of(total, list, pageNum, pageSize);
    }

    // ==================== MES同步日志 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createMesLog(MesSyncLogRequest request) {
        MesSyncLog logEntity = new MesSyncLog();
        BeanUtils.copyProperties(request, logEntity);
        logEntity.setSyncStatus("PENDING");
        mesSyncLogMapper.insert(logEntity);
        return logEntity.getLogId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMesLogStatus(Long id, String syncStatus, String responseData, String errorMessage) {
        mesSyncLogMapper.updateSyncStatus(id, syncStatus, responseData, errorMessage);
    }

    @Override
    public PageResult<MesSyncLog> pageMesLogs(Integer pageNum, Integer pageSize, String syncType, String syncDirection, String syncStatus, String referenceNo) {
        int offset = (pageNum - 1) * pageSize;
        List<MesSyncLog> list = mesSyncLogMapper.selectPage(offset, pageSize, syncType, syncDirection, syncStatus, referenceNo);
        Long total = mesSyncLogMapper.count(syncType, syncDirection, syncStatus, referenceNo);
        return PageResult.of(total, list, pageNum, pageSize);
    }

    // ==================== 私有批量组装 ====================

    private List<ProductResponse> assembleResponses(List<FinishProduct> list) {
        Set<Long> materialIds = list.stream().map(FinishProduct::getMaterialId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> staffIds = list.stream().map(FinishProduct::getQcStaffId).filter(Objects::nonNull).collect(Collectors.toSet());

        Map<Long, Material> materialMap = basicDataCacheService.getMaterialMap(materialIds);
        Map<Long, User> userMap = new HashMap<>();
        if (!staffIds.isEmpty() && userMapper != null) {
            List<User> users = userMapper.selectByIds(staffIds);
            if (users != null) {
                for (User u : users) {
                    if (u != null && u.getUserId() != null) {
                        userMap.put(u.getUserId(), u);
                    }
                }
            }
        }

        return list.stream().map(entity -> {
            ProductResponse response = new ProductResponse();
            BeanUtils.copyProperties(entity, response);

            Material material = materialMap.get(entity.getMaterialId());
            if (material != null) {
                response.setMaterialCode(material.getMaterialCode());
                response.setMaterialName(material.getMaterialName());
            }

            if (entity.getStatus() != null) {
                switch (entity.getStatus()) {
                    case "REGISTERED": response.setStatusDesc("已登记待入库"); break;
                    case "IN_STOCK": response.setStatusDesc("在库"); break;
                    case "OUTBOUND": response.setStatusDesc("已出库"); break;
                    case "QC_FAIL": response.setStatusDesc("校验不合格"); break;
                    default: response.setStatusDesc(entity.getStatus());
                }
            }

            if ("PASS".equals(entity.getQcResult())) {
                response.setQcResultDesc("合格");
            } else if ("FAIL".equals(entity.getQcResult())) {
                response.setQcResultDesc("不合格");
            }

            User user = userMap.get(entity.getQcStaffId());
            if (user != null) {
                response.setQcStaffName(user.getRealName());
            }
            return response;
        }).collect(Collectors.toList());
    }
}
