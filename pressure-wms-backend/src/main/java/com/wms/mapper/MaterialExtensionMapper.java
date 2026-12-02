package com.wms.mapper;

import com.wms.entity.MaterialExtension;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface MaterialExtensionMapper {
    int insert(MaterialExtension ext);
    int update(MaterialExtension ext);
    int deleteById(@Param("id") Long id);
    int deleteByMaterialId(@Param("materialId") Long materialId);
    int deleteBatch(@Param("ids") List<Long> ids);
    MaterialExtension selectById(@Param("id") Long id);
    List<MaterialExtension> selectByMaterialId(@Param("materialId") Long materialId);
    List<MaterialExtension> selectByAttrKey(@Param("attrKey") String attrKey);
    List<MaterialExtension> selectAll();
}