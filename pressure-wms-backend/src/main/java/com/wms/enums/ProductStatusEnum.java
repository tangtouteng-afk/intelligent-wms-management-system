package com.wms.enums;

import lombok.Getter;

@Getter
public enum ProductStatusEnum {

    REGISTERED("REGISTERED", "已登记待入库"),
    IN_STOCK("IN_STOCK", "在库"),
    OUTBOUND("OUTBOUND", "已出库"),
    QC_FAIL("QC_FAIL", "校验不合格");

    private final String code;
    private final String desc;

    ProductStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static ProductStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (ProductStatusEnum e : values()) {
            if (e.code.equals(code)) {
                return e;
            }
        }
        return null;
    }

    public static boolean isValid(String code) {
        return getByCode(code) != null;
    }
}
