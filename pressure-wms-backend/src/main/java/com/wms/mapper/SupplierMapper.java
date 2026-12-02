package com.wms.mapper;

import com.wms.entity.Supplier;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface SupplierMapper {

    int insert(Supplier supplier);

    int update(Supplier supplier);

    int deleteById(@Param("id") Long id);

    int deleteBatch(@Param("ids") List<Long> ids);

    Supplier selectById(@Param("id") Long id);

    Supplier selectByCode(@Param("supplierCode") String supplierCode);

    List<Supplier> selectPage(@Param("offset") int offset,
                              @Param("limit") int limit,
                              @Param("keyword") String keyword);

    Long count(@Param("keyword") String keyword);

    List<Supplier> selectAll();
}