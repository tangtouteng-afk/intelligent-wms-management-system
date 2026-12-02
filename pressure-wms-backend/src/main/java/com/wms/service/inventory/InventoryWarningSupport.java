package com.wms.service.inventory;

import com.wms.common.exception.BusinessException;
import com.wms.dto.InventoryWarning;
import com.wms.dto.InventoryWarningConfigRequest;
import com.wms.dto.InventoryWarningConfigResponse;
import com.wms.entity.InventoryWarningConfig;
import com.wms.entity.Material;
import com.wms.mapper.InventoryMapper;
import com.wms.mapper.InventoryWarningConfigMapper;
import com.wms.service.BasicDataCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.beans.BeanUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 库存预警配置维护与实时预警计算。 */
@Log4j2
@RequiredArgsConstructor
public final class InventoryWarningSupport {

    private final InventoryMapper inventoryMapper;
    private final InventoryWarningConfigMapper inventoryWarningConfigMapper;
    private final BasicDataCacheService basicDataCacheService;

    public List<InventoryWarningConfigResponse> listWarningConfigs() {
        log.info("查询预警配置列表");

        List<InventoryWarningConfig> list = inventoryWarningConfigMapper.selectList(null);
        if (list == null || list.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> materialIds = list.stream().map(InventoryWarningConfig::getMaterialId).filter(Objects::nonNull).collect(Collectors.toSet());
        Map<Long, Material> materialMap = basicDataCacheService.getMaterialMap(materialIds);

        return list.stream().map(entity -> {
            InventoryWarningConfigResponse response = new InventoryWarningConfigResponse();
            BeanUtils.copyProperties(entity, response);

            Material material = materialMap.get(entity.getMaterialId());
            if (material != null) {
                response.setMaterialCode(material.getMaterialCode());
                response.setMaterialName(material.getMaterialName());
            }

            if ("LOW".equals(entity.getWarnType())) {
                response.setWarnTypeDesc("低于最低库存");
            } else if ("HIGH".equals(entity.getWarnType())) {
                response.setWarnTypeDesc("高于最高库存");
            } else if ("BOTH".equals(entity.getWarnType())) {
                response.setWarnTypeDesc("双向预警");
            }
            return response;
        }).collect(Collectors.toList());
    }

    public void saveWarningConfig(InventoryWarningConfigRequest request) {
        validateWarningConfig(request);
        log.info("保存预警配置，物料ID={}", request.getMaterialId());

        InventoryWarningConfig config = new InventoryWarningConfig();
        BeanUtils.copyProperties(request, config);
        config.setIsEnabled(1);
        inventoryWarningConfigMapper.insert(config);
    }

    public void updateWarningConfig(InventoryWarningConfigRequest request) {
        validateWarningConfig(request);
        log.info("更新预警配置，配置ID={}", request.getConfigId());

        if (request.getConfigId() == null) {
            throw new BusinessException("配置ID不能为空");
        }

        InventoryWarningConfig config = inventoryWarningConfigMapper.selectById(request.getConfigId());
        if (config == null) {
            throw new BusinessException("预警配置不存在");
        }

        BeanUtils.copyProperties(request, config);
        inventoryWarningConfigMapper.updateById(config);
    }

    public List<InventoryWarning> getInventoryWarnings() {
        List<InventoryWarning> result = new ArrayList<>();

        List<InventoryWarningConfig> configs = inventoryWarningConfigMapper.selectEnabled();
        if (configs == null || configs.isEmpty()) {
            return result;
        }

        Set<Long> materialIds = configs.stream()
                .map(InventoryWarningConfig::getMaterialId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (materialIds.isEmpty()) {
            return result;
        }

        Map<Long, Material> materialMap = basicDataCacheService.getMaterialMap(materialIds);
        Map<Long, BigDecimal> stockMap = new HashMap<>();
        List<Map<String, Object>> stockRows = inventoryMapper.sumQuantityByMaterialIds(materialIds);
        if (stockRows != null) {
            for (Map<String, Object> row : stockRows) {
                Object midObj = row.get("materialId");
                Object qtyObj = row.get("totalQuantity");
                if (midObj instanceof Number) {
                    BigDecimal qty = qtyObj instanceof BigDecimal ? (BigDecimal) qtyObj
                            : (qtyObj != null ? new BigDecimal(qtyObj.toString()) : BigDecimal.ZERO);
                    stockMap.put(((Number) midObj).longValue(), qty);
                }
            }
        }

        for (InventoryWarningConfig config : configs) {
            Material material = materialMap.get(config.getMaterialId());
            if (material == null) {
                continue;
            }
            BigDecimal totalStock = stockMap.getOrDefault(config.getMaterialId(), BigDecimal.ZERO);

            InventoryWarning dto = new InventoryWarning();
            dto.setMaterialId(material.getMaterialId());
            dto.setMaterialCode(material.getMaterialCode());
            dto.setMaterialName(material.getMaterialName());
            dto.setSpecification(material.getSpecification());
            dto.setUnit(material.getUnit());
            dto.setCurrentStock(totalStock);
            dto.setMinThreshold(config.getMinThreshold());
            dto.setMaxThreshold(config.getMaxThreshold());

            String warnType = config.getWarnType();
            if (("BOTH".equals(warnType) || "LOW".equals(warnType)) && config.getMinThreshold() != null) {
                if (totalStock.compareTo(config.getMinThreshold()) < 0) {
                    dto.setWarningLevel("LOW");
                    dto.setWarningMessage("库存不足，当前库存 " + totalStock + "，低于预警值 " + config.getMinThreshold());
                }
            }
            if (("BOTH".equals(warnType) || "HIGH".equals(warnType)) && config.getMaxThreshold() != null) {
                if (totalStock.compareTo(config.getMaxThreshold()) > 0) {
                    if ("LOW".equals(dto.getWarningLevel())) {
                        dto.setWarningLevel("BOTH");
                        dto.setWarningMessage("库存异常：既低于最低值又高于最高值（请检查配置）");
                    } else {
                        dto.setWarningLevel("HIGH");
                        dto.setWarningMessage("库存超量，当前库存 " + totalStock + "，超过预警值 " + config.getMaxThreshold());
                    }
                }
            }

            if (dto.getWarningLevel() != null && !"NORMAL".equals(dto.getWarningLevel())) {
                result.add(dto);
            }
        }
        return result;
    }

    private void validateWarningConfig(InventoryWarningConfigRequest request) {
        if (request == null || request.getMaterialId() == null
                || basicDataCacheService.getMaterial(request.getMaterialId()) == null) {
            throw new BusinessException("请选择有效物料");
        }
        String type = request.getWarnType();
        if (!"LOW".equals(type) && !"HIGH".equals(type) && !"BOTH".equals(type)) {
            throw new BusinessException("请选择有效预警类型");
        }
        BigDecimal min = request.getMinThreshold();
        BigDecimal max = request.getMaxThreshold();
        if ((!"HIGH".equals(type) && (min == null || min.signum() < 0))
                || (!"LOW".equals(type) && (max == null || max.signum() < 0))) {
            throw new BusinessException("请填写大于等于0的预警阈值");
        }
        if ("BOTH".equals(type) && min.compareTo(max) > 0) {
            throw new BusinessException("库存下限不能大于上限");
        }
        if ("HIGH".equals(type)) request.setMinThreshold(null);
        if ("LOW".equals(type)) request.setMaxThreshold(null);
    }
}
