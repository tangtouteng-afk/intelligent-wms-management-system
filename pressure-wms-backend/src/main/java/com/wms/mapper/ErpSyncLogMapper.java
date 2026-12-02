package com.wms.mapper;

import com.wms.entity.ErpSyncLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * ERP同步日志Mapper接口
 */
@Mapper
public interface ErpSyncLogMapper {

    /**
     * 新增ERP同步日志
     */
    int insert(
            ErpSyncLog erpSyncLog
    );

    /**
     * 修改ERP同步日志
     */
    int updateById(
            ErpSyncLog erpSyncLog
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
    ErpSyncLog selectById(
            @Param("logId")
            Long logId
    );

    /**
     * 分页查询ERP同步日志
     */
    List<ErpSyncLog> selectPage(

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