package com.wms.mapper;

import com.wms.entity.InboundDetail;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface InboundDetailMapper {

    int insert(InboundDetail detail);

    int reserveProducts(InboundDetail detail);

    List<String> selectSerialNos(@Param("detailId") Long detailId);

    int storeProducts(@Param("detailId") Long detailId);

    int releaseProducts(@Param("inboundId") Long inboundId);

    int countBatchProducts(@Param("materialId") Long materialId, @Param("batchNo") String batchNo);

    int deleteById(@Param("id") Long id);

    int updateById(InboundDetail detail);

    InboundDetail selectById(@Param("id") Long id);

    List<InboundDetail> selectByInboundId(@Param("inboundId") Long inboundId);

    List<InboundDetail> selectByBatchNo(@Param("batchNo") String batchNo);

    List<InboundDetail> selectRecentWithBatch(@Param("limit") int limit);
}
