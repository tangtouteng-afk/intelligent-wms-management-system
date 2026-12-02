package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Data
public class CountResponse {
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

    private List<DetailVO> details;

    @Data
    public static class DetailVO {
        private Long detailId;
        private Long countId;
        private Long materialId;
        private Long locationId;
        private String batchNo;
        private BigDecimal systemQuantity;
        private BigDecimal actualQuantity;
        private BigDecimal diffQuantity;
        private String diffReason;
        private String reviewStatus;
        private LocalDateTime createdTime;
        private LocalDateTime updatedTime;
    }
}