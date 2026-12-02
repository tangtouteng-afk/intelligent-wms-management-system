package com.wms.mapper;

import com.wms.entity.BatchRelationship;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

/**
 * 批次关系 Mapper 接口
 */
@Mapper
public interface BatchRelationshipMapper {

    /**
     * 新增批次关系
     *
     * @param relationship 批次关系
     * @return 影响行数
     */
    int insert(BatchRelationship relationship);

    /**
     * 根据ID删除批次关系
     *
     * @param id 关系ID
     * @return 影响行数
     */
    int deleteById(@Param("id") Long id);

    /**
     * 根据父批次号删除批次关系
     *
     * @param parentBatchNo 父批次号
     * @return 影响行数
     */
    int deleteByParentBatchNo(@Param("parentBatchNo") String parentBatchNo);

    /**
     * 根据ID查询批次关系
     *
     * @param id 关系ID
     * @return 批次关系
     */
    BatchRelationship selectById(@Param("id") Long id);

    /**
     * 根据父批次号查询子批次列表（正向追溯）
     *
     * @param parentBatchNo 父批次号
     * @return 批次关系列表
     */
    List<BatchRelationship> selectByParentBatchNo(@Param("parentBatchNo") String parentBatchNo);

    /**
     * 根据子批次号查询父批次列表（反向追溯）
     *
     * @param childBatchNo 子批次号
     * @return 批次关系列表
     */
    List<BatchRelationship> selectByChildBatchNo(@Param("childBatchNo") String childBatchNo);

    /**
     * 分页查询批次关系
     *
     * @param offset       偏移量
     * @param limit        每页大小
     * @param relationship 查询条件
     * @return 批次关系列表
     */
    List<BatchRelationship> selectPage(@Param("offset") int offset,
                                        @Param("limit") int limit,
                                        @Param("relationship") BatchRelationship relationship);

    /**
     * 统计符合条件的批次关系总数
     *
     * @param relationship 查询条件
     * @return 总数
     */
    Long count(@Param("relationship") BatchRelationship relationship);
}