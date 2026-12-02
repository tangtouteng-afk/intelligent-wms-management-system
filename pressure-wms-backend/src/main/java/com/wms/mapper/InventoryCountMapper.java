package com.wms.mapper;

import com.wms.entity.InventoryCount;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface InventoryCountMapper {

    int insert(InventoryCount count);

    int deleteById(@Param("id") Long id);

    int updateById(InventoryCount count);

    InventoryCount selectById(@Param("id") Long id);

    InventoryCount selectByIdForUpdate(@Param("id") Long id);

    List<InventoryCount> selectAll();

    List<InventoryCount> selectPage(@Param("offset") int offset,
                                    @Param("pageSize") int pageSize,
                                    @Param("countNo") String countNo,
                                    @Param("status") String status,
                                    @Param("countType") String countType,
                                    @Param("storageId") Long storageId);

    int count(@Param("countNo") String countNo,
              @Param("status") String status,
              @Param("countType") String countType,
              @Param("storageId") Long storageId);

    int countByStorageId(@Param("storageId") Long storageId);
}
