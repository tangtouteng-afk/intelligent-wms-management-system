package com.wms.mapper;

import com.wms.entity.InventoryTransaction;
import com.wms.dto.InventoryQueryRequest;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 库存流水 Mapper 接口
 */
@Mapper
public interface InventoryTransactionMapper {

    /**
     * 插入流水记录
     */
    int insert(InventoryTransaction transaction);

    /**
     * 分页查询库存流水
     */
    List<InventoryTransaction> selectPage(@Param("offset") int offset,
                                           @Param("limit") int limit,
                                           @Param("request") InventoryQueryRequest request);

    /**
     * 统计流水数量
     */
    Long count(@Param("request") InventoryQueryRequest request);
}