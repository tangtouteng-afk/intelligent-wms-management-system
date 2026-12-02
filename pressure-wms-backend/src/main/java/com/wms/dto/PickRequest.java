package com.wms.dto;

import com.wms.entity.PickApplication;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

/**
 * 领料模块 请求入参DTO
 */
@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class PickRequest {
    /** 领料申请主单信息 */
    private PickApplication application;
}
