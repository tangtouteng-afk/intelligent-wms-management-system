package com.wms.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class PurchaseOrder {

    private Long poId;

    private String poNo;

    private Long supplierId;

    private String erpPoNo;

    private LocalDate orderDate;

    private LocalDate expectedDeliveryDate;

    private BigDecimal totalAmount;

    private String status;

    private String syncStatus;

    private Long createdBy;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;

    // ====== 非数据库字段 ======
    private List<PurchaseOrderDetail> details;
}