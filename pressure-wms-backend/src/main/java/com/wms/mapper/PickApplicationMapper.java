package com.wms.mapper;

import com.wms.entity.PickApplication;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import java.util.List;

/**
 * 领料申请 Mapper 接口
 */
@Mapper
public interface PickApplicationMapper {

    /**
     * 插入领料申请
     */
    int insert(PickApplication application);

    /**
     * 根据ID更新领料申请
     */
    int updateById(PickApplication application);

    /** 仅在原状态仍匹配时流转，不覆盖审批人、备注等字段。 */
    int updateStatusCas(@Param("applicationId") Long applicationId,
                        @Param("expectedStatus") String expectedStatus,
                        @Param("newStatus") String newStatus);

    /**
     * 根据ID查询领料申请
     */
    PickApplication selectById(@Param("applicationId") Long applicationId);

    /**
     * 根据申请编号查询
     */
    PickApplication selectByApplicationNo(@Param("applicationNo") String applicationNo);

    /**
     * 查询领料申请列表
     */
    List<PickApplication> selectList(PickApplication application);

    /**
     * 数据库物理分页查询领料申请
     */
    List<PickApplication> selectPage(@Param("cond") PickApplication application,
                                     @Param("offset") int offset,
                                     @Param("limit") int limit);

    /**
     * 统计符合条件的领料申请总数
     */
    long count(@Param("cond") PickApplication application);

    /**
     * 原子更新审批状态并记录实际审批人与审批时间
     */
    int updateApprovalStatusCas(@Param("applicationId") Long applicationId,
                                @Param("expectedStatus") String expectedStatus,
                                @Param("newStatus") String newStatus,
                                @Param("approvedBy") Long approvedBy,
                                @Param("approvedTime") java.time.LocalDateTime approvedTime,
                                @Param("remark") String remark);

    /**
     * 根据申请人ID查询
     */
    List<PickApplication> selectByApplicantId(@Param("applicantId") Long applicantId);

    /**
     * 根据状态查询
     */
    List<PickApplication> selectByStatus(@Param("status") String status);

    /**
     * 删除领料申请
     */
    int deleteById(@Param("applicationId") Long applicationId);

    /**
     * 根据状态统计领料申请数量
     */
    int countByStatus(@Param("status") String status);
}
