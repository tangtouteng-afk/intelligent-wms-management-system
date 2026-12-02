package com.wms.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class LocationResponse {

    private Long locationId;

    private Long storageId;

    private String locationCode;

    private String locationName;

    private Integer isOccupied;

    private Integer status;

    private LocalDateTime createdTime;

    private LocalDateTime updatedTime;
}