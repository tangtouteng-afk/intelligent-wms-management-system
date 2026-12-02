package com.wms.mapper;

import com.wms.entity.InventoryWarningConfig;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 库存预警配置 Mapper 接口
 */
@Mapper
public interface InventoryWarningConfigMapper {

    /**
     * 插入预警配置
     */
    int insert(InventoryWarningConfig config);

    /**
     * 根据ID更新预警配置
     */
    int updateById(InventoryWarningConfig config);

    /**
     * 根据ID查询预警配置
     */
    InventoryWarningConfig selectById(@Param("id") Long id);

    /**
     * 查询预警配置列表
     */
    List<InventoryWarningConfig> selectList(@Param("condition") InventoryWarningConfig condition);

    /**
     * 查询所有启用的预警配置
     */
    List<InventoryWarningConfig> selectEnabled();

    /**
     * 根据物料ID查询预警配置
     */
    InventoryWarningConfig selectByMaterialId(@Param("materialId") Long materialId);
}