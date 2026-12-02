package com.wms.entity;

import lombok.Data;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 领料申请表
 */
@Data
public class PickApplication implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 申请ID */
    private Long applicationId;

    /** 申请编号 */
    private String applicationNo;

    /** 申请领用物料ID */
    private Long materialId;

    /** Requested quantity; NULL only for legacy applications. */
    private java.math.BigDecimal quantity;

    /** 物料名称（兼容旧字段名 work_order_no） */
    private String workOrderNo;

    /** 生产工单号 */
    private String prodWorkOrderNo;

    /** 申请人ID（生产领料员） */
    private Long applicantId;

    /** 申请部门ID（生产车间） */
    private Long deptId;

    /** 自动绑定的分管仓库管理员ID */
    private Long approverId;

    /** 实际审批操作人ID（分管仓库管理员或紧急代审超级管理员） */
    private Long approvedBy;

    /** 实际审批时间 */
    private LocalDateTime approvedTime;

    /** 期望领料日期 */
    private LocalDate expectedPickDate;

    /** 状态：DRAFT/SUBMITTED/APPROVED/REJECTED/PICKING/COMPLETED/CANCELLED */
    private String status;

    /** 备注 */
    private String remark;

    /** 创建时间 */
    private LocalDateTime createdTime;

    /** 更新时间 */
    private LocalDateTime updatedTime;

    // ==================== 关联展示字段（非表持久化列） ====================

    /** 物料编码 */
    private String materialCode;

    /** 物料名称（供前端列表与详情直接绑定） */
    private String materialName;

    /** 申请人真实姓名 */
    private String applicantName;

    /** 绑定的分管仓库管理员姓名 */
    private String approverName;

    /** 实际审批人姓名 */
    private String approvedByName;
}
