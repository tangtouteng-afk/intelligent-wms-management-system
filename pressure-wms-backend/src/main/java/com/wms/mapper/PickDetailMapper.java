package com.wms.mapper;

import com.wms.entity.PickDetail;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

/**
 * 领料单明细 Mapper 接口
 */
@Mapper
public interface PickDetailMapper {

    /**
     * 插入领料明细
     */
    int insert(PickDetail pickDetail);

    int insertReturn(@Param("detailId") Long detailId, @Param("quantity") java.math.BigDecimal quantity,
                     @Param("operatorId") Long operatorId, @Param("reason") String reason);

    List<PickDetail.ReturnEntry> selectReturns(@Param("pickId") Long pickId);

    /**
     * 批量插入领料明细
     */
    int batchInsert(List<PickDetail> details);

    /**
     * 根据ID更新领料明细
     */
    int updateById(PickDetail pickDetail);

    /**
     * 根据ID查询领料明细
     */
    PickDetail selectById(@Param("detailId") Long detailId);

    /**
     * 根据领料单ID查询明细列表
     */
    List<PickDetail> selectByPickId(@Param("pickId") Long pickId);

    /**
     * 根据批次号查询领料明细列表
     */
    List<PickDetail> selectByBatchNo(@Param("batchNo") String batchNo);

    /**
     * 查询领料明细列表（可分页）
     */
    List<PickDetail> selectList(PickDetail pickDetail);

    /**
     * 根据领料单ID删除明细
     */
    int deleteByPickId(@Param("pickId") Long pickId);

    /**
     * 根据ID删除明细
     */
    int deleteById(@Param("detailId") Long detailId);
}