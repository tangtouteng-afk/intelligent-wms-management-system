package com.wms.mapper;

import com.wms.entity.Location;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.Collection;
import java.util.List;

@Mapper
public interface LocationMapper {
    int insert(Location location);
    int update(Location location);
    int deleteById(@Param("id") Long id);
    int deleteBatch(@Param("ids") List<Long> ids);
    Location selectById(@Param("id") Long id);
    List<Location> selectByIds(@Param("ids") Collection<Long> ids);
    Location selectByCode(@Param("locationCode") String locationCode);
    List<Location> selectByStorageId(@Param("storageId") Long storageId);

    @org.apache.ibatis.annotations.Select("SELECT l.location_id FROM location l JOIN storage s ON s.storage_id=l.storage_id "
            + "WHERE s.storage_id=#{storageId} AND s.status=1 AND l.status=1")
    java.util.Set<Long> activeIdsInStorage(@Param("storageId") Long storageId);
    List<Location> selectPage(@Param("offset") int offset, @Param("limit") int limit, @Param("keyword") String keyword);
    Long count(@Param("keyword") String keyword);
    List<Location> selectAll();
}
