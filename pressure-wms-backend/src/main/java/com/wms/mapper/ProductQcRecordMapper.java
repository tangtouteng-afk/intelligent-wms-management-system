package com.wms.mapper;

import com.wms.entity.ProductQcRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 成品校验记录Mapper接口
 */
@Mapper
public interface ProductQcRecordMapper {

    /**
     * 新增校验记录
     */
    int insert(
            ProductQcRecord productQcRecord
    );

    /**
     * 根据ID修改校验记录
     */
    int updateById(
            ProductQcRecord productQcRecord
    );

    /**
     * 根据ID删除校验记录
     */
    int deleteById(
            @Param("qcId")
            Long qcId
    );

    /**
     * 根据ID查询校验记录
     */
    ProductQcRecord selectById(
            @Param("qcId")
            Long qcId
    );

    /**
     * 查询某个成品的全部校验记录
     */
    List<ProductQcRecord> selectByProductId(

            @Param("productId")
            Long productId

    );

    /**
     * 分页查询校验记录
     */
    List<ProductQcRecord> selectPage(

            @Param("offset")
            Integer offset,

            @Param("pageSize")
            Integer pageSize,

            @Param("qcNo")
            String qcNo,

            @Param("productId")
            Long productId,

            @Param("qcResult")
            String qcResult

    );

    /**
     * 查询符合条件的数据总数
     */
    long count(

            @Param("qcNo")
            String qcNo,

            @Param("productId")
            Long productId,

            @Param("qcResult")
            String qcResult

    );
}