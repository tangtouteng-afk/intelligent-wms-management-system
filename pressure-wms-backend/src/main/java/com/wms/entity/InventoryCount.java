package com.wms.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class InventoryCount {

    private Long countId;

    private String countNo;

    private String countType;

    private Long storageId;

    private Long operatorId;

    private Long counterId;

    private LocalDate countDate;

    private String status;

    private Integer totalItems;

    private Integer diffItems;

    private String remark;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;

    // 非数据库字段
    private List<CountDetail> details;
}