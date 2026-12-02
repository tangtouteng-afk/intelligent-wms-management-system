package com.wms.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 领料退料（冲销）请求
 */
@Data
public class PickReturnRequest {

    /** 退料原因 */
    private String reason;

    private String requestId;

    /** 退料明细列表 */
    private List<PickReturnItem> items;

    @Data
    public static class PickReturnItem {
        /** 领料明细ID */
        private Long detailId;

        /** 本次退料数量 */
        private BigDecimal returnQuantity;
    }
}
