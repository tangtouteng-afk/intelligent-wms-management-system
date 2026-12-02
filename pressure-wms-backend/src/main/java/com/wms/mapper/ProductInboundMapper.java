package com.wms.mapper;

import com.wms.entity.ProductInbound;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 成品入库单Mapper接口
 */
@Mapper
public interface ProductInboundMapper {

    /**
     * 新增成品入库单
     */
    int insert(ProductInbound productInbound);

    /**
     * 根据ID修改成品入库单
     */
    int updateById(ProductInbound productInbound);

    /**
     * 根据ID删除成品入库单
     */
    int deleteById(
            @Param("inboundId")
            Long inboundId
    );

    /**
     * 根据ID查询成品入库单
     */
    ProductInbound selectById(
            @Param("inboundId")
            Long inboundId
    );

    /**
     * 分页查询成品入库单
     */
    List<ProductInbound> selectPage(

            @Param("offset")
            Integer offset,

            @Param("pageSize")
            Integer pageSize,

            @Param("inboundNo")
            String inboundNo,

            @Param("workOrderNo")
            String workOrderNo,

            @Param("status")
            String status

    );

    /**
     * 查询符合条件的数据总数
     */
    long count(

            @Param("inboundNo")
            String inboundNo,

            @Param("workOrderNo")
            String workOrderNo,

            @Param("status")
            String status

    );

    /**
     * 修改入库状态
     */
    int updateStatus(

            @Param("inboundId")
            Long inboundId,

            @Param("status")
            String status

    );

    /**
     * 修改MES同步状态
     */
    int updateSyncStatus(

            @Param("inboundId")
            Long inboundId,

            @Param("syncStatus")
            String syncStatus

    );
}