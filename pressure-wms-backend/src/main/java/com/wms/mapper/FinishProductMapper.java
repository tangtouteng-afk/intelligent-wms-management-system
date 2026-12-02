package com.wms.mapper;

import com.wms.entity.FinishProduct;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 成品Mapper接口
 */
@Mapper
public interface FinishProductMapper {

    /**
     * 新增成品
     */
    int insert(FinishProduct finishProduct);

    /**
     * 根据ID修改成品
     */
    int updateById(FinishProduct finishProduct);

    FinishProduct selectByIdForUpdate(@Param("productId") Long productId);

    /**
     * 根据ID删除成品
     */
    int deleteById(
            @Param("productId") Long productId
    );

    /**
     * 根据ID查询成品
     */
    FinishProduct selectById(
            @Param("productId") Long productId
    );

    /**
    * 根据序列号查询成品
     */
     FinishProduct selectBySerialNo(@Param("serialNo") String serialNo);


     /**
     * 根据批次号查询成品列表
     * @param batchNo 批次号
     * @return 成品列表
     */
     List<FinishProduct> selectByBatchNo(@Param("batchNo") String batchNo);

    /**
     * 分页查询成品
     */
    List<FinishProduct> selectPage(

            @Param("offset")
            Integer offset,

            @Param("pageSize")
            Integer pageSize,

            @Param("serialNo")
            String serialNo,

            @Param("status")
            String status,

            @Param("qcResult")
            String qcResult,
            @Param("materialId") Long materialId,
            @Param("productionBatchNo") String productionBatchNo

    );

    /**
     * 查询符合条件的数据总数
     */
    long count(

            @Param("serialNo")
            String serialNo,

            @Param("status")
            String status,

            @Param("qcResult")
            String qcResult,
            @Param("materialId") Long materialId,
            @Param("productionBatchNo") String productionBatchNo

    );

    /**
     * 修改成品状态
     */
    int updateStatus(

            @Param("productId")
            Long productId,

            @Param("status")
            String status

    );

    /**
     * 更新成品校验结果
     */
    int updateQcResult(

            @Param("productId")
            Long productId,

            @Param("qcResult")
            String qcResult,

            @Param("qcDate")
            LocalDateTime qcDate,

            @Param("qcStaffId")
            Long qcStaffId,

            @Param("status")
            String status

    );
}
