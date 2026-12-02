package com.wms.entity;

import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 出库明细与成品序列号关联表
 */
@Data
public class OutboundDetailProduct implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long outboundId;

    private Long outboundDetailId;

    private Long productId;

    private String serialNo;

    private LocalDateTime createdTime;
}
