package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * MES同步日志实体类
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MesSyncLog extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 日志ID
     */
    private Long logId;

    /**
     * 同步类型
     * WORK_ORDER：生产工单
     * PICK_FEEDBACK：领料反馈
     * PRODUCT_INBOUND：成品入库
     */
    private String syncType;

    /**
     * 同步方向
     * IN：MES传入WMS
     * OUT：WMS发送到MES
     */
    private String syncDirection;

    /**
     * 关联单据编号
     */
    private String referenceNo;

    /**
     * 请求数据
     */
    private String requestData;

    /**
     * 响应数据
     */
    private String responseData;

    /**
     * 同步状态
     * SUCCESS：成功
     * FAILED：失败
     * PENDING：等待处理
     */
    private String syncStatus;

    /**
     * 错误信息
     */
    private String errorMessage;

    /**
     * 重试次数
     */
    private Integer retryCount;

    /**
     * 操作人ID
     */
    private Long operatorId;
}