package com.wms.mapper;

import com.wms.entity.Company;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

@Mapper
public interface CompanyMapper {
    int insert(Company company);
    int update(Company company);
    int deleteById(@Param("id") Long id);
    int deleteBatch(@Param("ids") List<Long> ids);
    Company selectById(@Param("id") Long id);
    Company selectByCode(@Param("companyCode") String companyCode);
    List<Company> selectPage(@Param("offset") int offset, @Param("limit") int limit, @Param("keyword") String keyword);
    Long count(@Param("keyword") String keyword);
    List<Company> selectAll();
}