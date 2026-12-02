package com.wms.dto;

import com.wms.entity.PickApplication;
import com.wms.entity.PickDetail;
import com.wms.entity.PickDocument;
import lombok.Data;

import java.util.List;

/**
 * 领料模块 响应出参DTO
 */
@Data
public class PickResponse {
    private PickApplication application;
    private PickDocument pickDocument;
    private List<PickDetail> detailList;
}