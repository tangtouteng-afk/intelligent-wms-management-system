package com.wms.mapper;

import com.wms.entity.PickDocument;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

/**
 * 领料单 Mapper 接口
 */
@Mapper
public interface PickDocumentMapper {

    /**
     * 插入领料单
     */
    int insert(PickDocument pickDocument);

    String findReturnFingerprint(@Param("pickId") Long pickId, @Param("operatorId") Long operatorId,
                                 @Param("requestId") String requestId);

    int recordReturnRequest(@Param("pickId") Long pickId, @Param("operatorId") Long operatorId,
                            @Param("requestId") String requestId, @Param("fingerprint") String fingerprint);

    /**
     * 根据ID更新领料单
     */
    int updateById(PickDocument pickDocument);

    /**
     * 根据ID查询领料单
     */
    PickDocument selectById(@Param("pickId") Long pickId);

    PickDocument selectByIdForUpdate(@Param("pickId") Long pickId);

    /**
     * 根据领料单编号查询
     */
    PickDocument selectByPickNo(@Param("pickNo") String pickNo);

    /**
     * 查询领料单列表
     */
    List<PickDocument> selectList(PickDocument pickDocument);

    /**
     * 数据库物理分页查询领料单
     */
    List<PickDocument> selectPage(@Param("cond") PickDocument pickDocument,
                                  @Param("offset") int offset,
                                  @Param("limit") int limit);

    /**
     * 统计符合条件的领料单总数
     */
    long count(@Param("cond") PickDocument pickDocument);

    /**
     * 条件状态流转（防并发重入）
     */
    int updateStatusCas(@Param("pickId") Long pickId,
                        @Param("expectedStatus") String expectedStatus,
                        @Param("newStatus") String newStatus);

    /**
     * 根据申请ID查询
     */
    List<PickDocument> selectByApplicationId(@Param("applicationId") Long applicationId);

    /**
     * 根据状态查询
     */
    List<PickDocument> selectByStatus(@Param("status") String status);

    /**
     * 删除领料单
     */
    int deleteById(@Param("pickId") Long pickId);
}
