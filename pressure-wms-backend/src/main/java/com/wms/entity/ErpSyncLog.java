package com.wms.entity;

import com.wms.common.BaseEntity;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * ERP同步日志实体类
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class ErpSyncLog extends BaseEntity {

    private static final long serialVersionUID = 1L;

    /**
     * 日志ID
     */
    private Long logId;

    /**
     * 同步类型
     * PURCHASE_ORDER：采购订单
     * SALES_ORDER：销售订单
     * INVENTORY：库存
     */
    private String syncType;

    /**
     * 同步方向
     * IN：外部系统传入WMS
     * OUT：WMS发送到外部系统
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