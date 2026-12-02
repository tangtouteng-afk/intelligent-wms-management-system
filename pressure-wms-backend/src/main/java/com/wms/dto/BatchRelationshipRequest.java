package com.wms.dto;

import lombok.Data;

/**
 * 批次关系请求 DTO
 */
@Data
public class BatchRelationshipRequest {

    /**
     * 父批次号
     */
    private String parentBatchNo;

    /**
     * 子批次号
     */
    private String childBatchNo;

    /**
     * 物料ID
     */
    private Long materialId;

    /**
     * 关系类型：PRODUCTION-生产消耗，ASSEMBLY-组装使用
     */
    private String relationType;

    /**
     * 使用数量
     */
    private Double quantity;
}