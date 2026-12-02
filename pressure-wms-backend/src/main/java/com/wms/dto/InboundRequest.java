package com.wms.dto;

import lombok.Data;

/**
 * 入库单分页查询条件DTO
 */
@Data
public class InboundRequest {
    private Integer pageNum = 1;
    private Integer pageSize = 10;
    private String inboundNo;
    private String status;
    private String inboundType;
    private Long storageId;
}