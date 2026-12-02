package com.wms.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ErpSyncLogResponse {

    private Long logId;

    private String syncType;

    private String syncDirection;

    private String referenceNo;

    private String requestData;

    private String responseData;

    private String syncStatus;

    private String errorMessage;

    private Integer retryCount;

    private Long operatorId;

    private String operatorName;

    private LocalDateTime createdTime;
}