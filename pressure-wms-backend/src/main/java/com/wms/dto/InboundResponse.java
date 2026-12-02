package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 入库单返回VO
 */
@Data
public class InboundResponse {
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

    private List<DetailVO> details;

    @Data
    public static class DetailVO {
        private Long detailId;
        private Long inboundId;
        private Long materialId;
        private String materialCode;
        private String materialName;
        private Long locationId;
        private String batchNo;
        private BigDecimal quantity;
        private BigDecimal unitPrice;
        private BigDecimal totalAmount;
        private String qcResult;
        private List<String> serialNos;
        private LocalDateTime createdTime;
    }
}
