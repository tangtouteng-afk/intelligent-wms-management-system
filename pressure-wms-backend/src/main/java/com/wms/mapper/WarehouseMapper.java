package com.wms.mapper;

import com.wms.entity.Warehouse;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface WarehouseMapper {
    int insert(Warehouse warehouse);
    int update(Warehouse warehouse);
    int deleteById(@Param("id") Long id);
    int deleteBatch(@Param("ids") List<Long> ids);
    Warehouse selectById(@Param("id") Long id);
    Warehouse selectByCode(@Param("warehouseCode") String warehouseCode);
    List<Warehouse> selectByCompanyId(@Param("companyId") Long companyId);
    List<Warehouse> selectPage(@Param("offset") int offset, @Param("limit") int limit, @Param("keyword") String keyword);
    Long count(@Param("keyword") String keyword);
    List<Warehouse> selectAll();
}