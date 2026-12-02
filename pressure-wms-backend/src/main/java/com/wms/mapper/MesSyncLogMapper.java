package com.wms.mapper;

import com.wms.entity.MesSyncLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * MES同步日志Mapper接口
 */
@Mapper
public interface MesSyncLogMapper {

    /**
     * 新增MES同步日志
     */
    int insert(
            MesSyncLog mesSyncLog
    );

    /**
     * 修改MES同步日志
     */
    int updateById(
            MesSyncLog mesSyncLog
    );

    /**
     * 根据ID删除日志
     */
    int deleteById(
            @Param("logId")
            Long logId
    );

    /**
     * 根据ID查询日志
     */
    MesSyncLog selectById(
            @Param("logId")
            Long logId
    );

    /**
     * 分页查询MES同步日志
     */
    List<MesSyncLog> selectPage(

            @Param("offset")
            Integer offset,

            @Param("pageSize")
            Integer pageSize,

            @Param("syncType")
            String syncType,

            @Param("syncDirection")
            String syncDirection,

            @Param("syncStatus")
            String syncStatus,

            @Param("referenceNo")
            String referenceNo

    );

    /**
     * 查询符合条件的数据总数
     */
    long count(

            @Param("syncType")
            String syncType,

            @Param("syncDirection")
            String syncDirection,

            @Param("syncStatus")
            String syncStatus,

            @Param("referenceNo")
            String referenceNo

    );

    /**
     * 修改同步状态
     */
    int updateSyncStatus(

            @Param("logId")
            Long logId,

            @Param("syncStatus")
            String syncStatus,

            @Param("responseData")
            String responseData,

            @Param("errorMessage")
            String errorMessage

    );

    /**
     * 重试次数加1
     */
    int increaseRetryCount(

            @Param("logId")
            Long logId

    );
}