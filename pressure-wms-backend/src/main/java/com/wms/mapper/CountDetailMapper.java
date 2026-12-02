package com.wms.mapper;

import com.wms.entity.CountDetail;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface CountDetailMapper {

    int insert(CountDetail detail);

    int deleteById(@Param("id") Long id);

    int updateById(CountDetail detail);

    CountDetail selectById(@Param("id") Long id);

    List<CountDetail> selectByCountId(@Param("countId") Long countId);
}