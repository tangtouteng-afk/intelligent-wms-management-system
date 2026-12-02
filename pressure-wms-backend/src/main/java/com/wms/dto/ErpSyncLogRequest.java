package com.wms.dto;

import lombok.Data;

@Data
public class ErpSyncLogRequest {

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
}