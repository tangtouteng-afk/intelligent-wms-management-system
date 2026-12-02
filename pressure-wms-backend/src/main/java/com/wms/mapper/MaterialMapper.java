package com.wms.mapper;

import com.wms.entity.Material;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.Collection;
import java.util.List;
import java.util.Map;

@Mapper
public interface MaterialMapper {
    int insert(Material material);
    int update(Material material);
    int updateStatus(@Param("id") Long id, @Param("status") Integer status);
    int deleteById(@Param("id") Long id);
    int deleteBatch(@Param("ids") List<Long> ids);
    Material selectById(@Param("id") Long id);
    List<Material> selectByIds(@Param("ids") Collection<Long> ids);
    Material selectByCode(@Param("materialCode") String materialCode);
    List<Material> selectByCategory(@Param("category") String category);
    List<Material> selectPage(@Param("offset") int offset,
                          @Param("limit") int limit,
                          @Param("keyword") String keyword,
                          @Param("category") String category);

    Long count(@Param("keyword") String keyword,
           @Param("category") String category);
    List<Material> selectAll();
    List<Map<String, Object>> countByCategory();
    int countAll();
}