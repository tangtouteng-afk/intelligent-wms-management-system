package com.wms.entity;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class InboundDocument {

    private Long inboundId;

    private String inboundNo;

    private String inboundType;

    private Long poId;

    private Long storageId;

    private Long operatorId;

    private LocalDateTime inboundDate;

    private BigDecimal totalQuantity;

    private String status;

    private String syncStatus;

    private String remark;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;

    // 非数据库字段
    private List<InboundDetail> details;
}