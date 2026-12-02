package com.wms.mapper;

import com.wms.entity.Storage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.Collection;
import java.util.List;

@Mapper
public interface StorageMapper {
    int insert(Storage storage);
    int update(Storage storage);
    int deleteById(@Param("id") Long id);
    int deleteBatch(@Param("ids") List<Long> ids);
    Storage selectById(@Param("id") Long id);
    List<Storage> selectByIds(@Param("ids") Collection<Long> ids);
    Storage selectByCode(@Param("storageCode") String storageCode);
    List<Storage> selectByWarehouseId(@Param("warehouseId") Long warehouseId);
    List<Storage> selectPage(@Param("offset") int offset, @Param("limit") int limit, @Param("keyword") String keyword);
    Long count(@Param("keyword") String keyword);
    List<Storage> selectAll();
}