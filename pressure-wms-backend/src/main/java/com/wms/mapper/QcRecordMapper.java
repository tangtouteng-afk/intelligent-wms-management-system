package com.wms.mapper;

import com.wms.entity.QcRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface QcRecordMapper {

    int insert(QcRecord record);

    int deleteById(@Param("id") Long id);

    int updateById(QcRecord record);

    QcRecord selectById(@Param("id") Long id);

    List<QcRecord> selectByInboundDetailId(@Param("inboundDetailId") Long inboundDetailId);

    List<QcRecord> selectByInboundId(@Param("inboundId") Long inboundId);
}