package com.wms.mapper;

import com.wms.entity.OutboundDetailProduct;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface OutboundDetailProductMapper {

    int insert(OutboundDetailProduct record);

    List<OutboundDetailProduct> selectByOutboundDetailId(@Param("outboundDetailId") Long outboundDetailId);

    List<OutboundDetailProduct> selectByOutboundId(@Param("outboundId") Long outboundId);

    OutboundDetailProduct selectByProductId(@Param("productId") Long productId);

    int deleteByOutboundId(@Param("outboundId") Long outboundId);
}
