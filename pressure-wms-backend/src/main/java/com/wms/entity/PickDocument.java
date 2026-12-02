package com.wms.entity;

import lombok.Data;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 领料单表
 */
@Data
public class PickDocument implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 领料单ID */
    private Long pickId;

    /** 领料单编号 */
    private String pickNo;

    /** 关联申请ID */
    private Long applicationId;

    /** 出库仓库ID */
    private Long storageId;

    /** 操作人ID（仓管员） */
    private Long operatorId;

    /** 领料日期 */
    private LocalDateTime pickDate;

    /** 总数量 */
    private BigDecimal totalQuantity;

    /** 状态：CREATED/PICKING/CHECKING/COMPLETED/CANCELLED */
    private String status;

    /** MES同步状态：PENDING/SYNCED/FAILED */
    private String syncStatus;

    /** 签字确认人（生产领料员） */
    private String signedBy;

    /** 签字确认时间 */
    private LocalDateTime signedTime;

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createdTime;

    /** 更新时间 */
    private LocalDateTime updatedTime;

    // ==================== 关联展示字段（非表持久化列） ====================

    /** 关联领料申请编号 */
    private String applicationNo;

    /** 关联生产工单号 */
    private String prodWorkOrderNo;

    /** 申请领用物料ID */
    private Long materialId;

    /** 物料编码 */
    private String materialCode;

    /** 物料名称 */
    private String materialName;

    /** 出库仓库名称 */
    private String storageName;
}
