package com.wms.mapper;

import com.wms.entity.OutboundDocument;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 出库单Mapper接口
 */
@Mapper
public interface OutboundDocumentMapper {

    /**
     * 新增出库单
     */
    int insert(OutboundDocument outboundDocument);

    /**
     * 根据ID修改出库单
     */
    int updateById(OutboundDocument outboundDocument);

    /**
     * 根据ID删除出库单
     */
    int deleteById(@Param("outboundId") Long outboundId);

    /**
     * 根据ID查询出库单
     */
    OutboundDocument selectById(
            @Param("outboundId") Long outboundId
    );

    OutboundDocument selectByIdForUpdate(@Param("outboundId") Long outboundId);

    Long selectPickReceiptForUpdate(@Param("pickId") Long pickId);

    int claimPickReceipt(@Param("pickId") Long pickId, @Param("outboundId") Long outboundId);

    /**
     * 分页查询出库单
     */
    List<OutboundDocument> selectPage(
            @Param("offset") Integer offset,
            @Param("pageSize") Integer pageSize,
            @Param("outboundNo") String outboundNo,
            @Param("outboundType") String outboundType,
            @Param("status") String status
    );

    /**
     * 查询符合条件的数据总数
     */
    long count(
            @Param("outboundNo") String outboundNo,
            @Param("outboundType") String outboundType,
            @Param("status") String status
    );

    /**
     * 统计出库单总数
     */
     int countAll();

    /**
     * 修改出库状态
     */
    int updateStatus(@Param("id") Long id, @Param("status") String status);

    /**
     * 条件状态流转（防并发重复确认/取消）
     */
    int updateStatusCas(@Param("id") Long id,
                        @Param("expectedStatus") String expectedStatus,
                        @Param("newStatus") String newStatus);

/**
 * 修改同步状态
 */
int updateSyncStatus(@Param("id") Long id, @Param("syncStatus") String syncStatus);
}
