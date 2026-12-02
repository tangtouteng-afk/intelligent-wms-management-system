package com.wms.dto;

import lombok.Data;

/**
 * 盘点分页查询参数封装
 */
@Data
public class CountRequest {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String countNo;
    private String status;
    private String countType;
    private Long storageId;
}