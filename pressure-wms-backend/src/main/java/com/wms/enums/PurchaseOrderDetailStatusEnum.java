package com.wms.enums;

import lombok.Getter;

@Getter
public enum PurchaseOrderDetailStatusEnum {

    PENDING("PENDING", "待收货"),
    PARTIAL("PARTIAL", "部分收货"),
    COMPLETED("COMPLETED", "已收齐");

    private final String code;
    private final String desc;

    PurchaseOrderDetailStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static PurchaseOrderDetailStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (PurchaseOrderDetailStatusEnum e : values()) {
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