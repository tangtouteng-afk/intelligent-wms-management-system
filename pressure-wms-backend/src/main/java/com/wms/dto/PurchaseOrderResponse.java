package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 采购订单返回VO
 */
@Data
public class PurchaseOrderResponse {
    private Long poId;
    private String poNo;
    private Long supplierId;
    private String erpPoNo;
    private String supplierName;
    private LocalDate orderDate;
    private LocalDate expectedDeliveryDate;
    private BigDecimal totalAmount;
    private String status;
    private String syncStatus;
    private Long createdBy;
    private LocalDateTime createdTime;
    private LocalDateTime updatedTime;

    private List<DetailVO> details;

    @Data
    public static class DetailVO {
        private Long detailId;
        private Long poId;
        private Long materialId;
        private BigDecimal quantity;
        private BigDecimal receivedQuantity;
        private BigDecimal inboundQuantity;
        private BigDecimal unitPrice;
        private BigDecimal amount;
        private LocalDate expectedDeliveryDate;
        private String status;
        private LocalDateTime createdTime;
        private LocalDateTime updatedTime;
        private String materialName;
    }
}