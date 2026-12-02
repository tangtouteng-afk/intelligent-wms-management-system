package com.wms.mapper;

import com.wms.entity.OutboundDetail;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 出库明细Mapper接口
 */
@Mapper
public interface OutboundDetailMapper {

    /**
     * 新增出库明细
     */
    int insert(OutboundDetail outboundDetail);

    /**
     * 根据ID修改出库明细
     */
    int updateById(OutboundDetail outboundDetail);

    /**
     * 根据明细ID删除
     */
    int deleteById(
            @Param("detailId") Long detailId
    );

    /**
     * 删除某个出库单的全部明细
     */
    int deleteByOutboundId(
            @Param("outboundId") Long outboundId
    );

    /**
     * 根据明细ID查询
     */
    OutboundDetail selectById(
            @Param("detailId") Long detailId
    );

    /**
     * 查询某个出库单的全部明细
     */
    List<OutboundDetail> selectByOutboundId(
            @Param("outboundId") Long outboundId
    );

    List<OutboundDetail> selectByBatchNo(@Param("batchNo") String batchNo);

    List<OutboundDetail> selectByMaterialId(@Param("materialId") Long materialId);
}