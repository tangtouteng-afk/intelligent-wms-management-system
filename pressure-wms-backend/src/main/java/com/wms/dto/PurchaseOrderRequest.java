package com.wms.dto;

import lombok.Data;

/**
 * 采购订单分页查询条件DTO
 */
@Data
public class PurchaseOrderRequest {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String poNo;
    private Long supplierId;
    private String status;
}