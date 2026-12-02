package com.wms.mapper;

import com.wms.entity.TraceabilityChain;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 追溯链 Mapper 接口
 */
@Mapper
public interface TraceabilityChainMapper {

    int insert(TraceabilityChain chain);

    int updateById(TraceabilityChain chain);

    int deleteById(@Param("traceId") Long traceId);

    TraceabilityChain selectById(@Param("traceId") Long traceId);

    TraceabilityChain selectByTraceNo(@Param("traceNo") String traceNo);

    TraceabilityChain selectByProductId(@Param("productId") Long productId);

    List<TraceabilityChain> selectByBatchNo(@Param("batchNo") String batchNo);

    List<TraceabilityChain> selectByWorkOrderNo(@Param("workOrderNo") String workOrderNo);

    List<TraceabilityChain> selectPage(@Param("offset") int offset,
                                       @Param("limit") int limit,
                                       @Param("chain") TraceabilityChain chain);

    Long count(@Param("chain") TraceabilityChain chain);
}
