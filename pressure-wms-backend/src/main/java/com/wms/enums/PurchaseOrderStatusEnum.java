package com.wms.enums;

import lombok.Getter;

@Getter
public enum PurchaseOrderStatusEnum {

    CREATED("CREATED", "已创建"),
    SUBMITTED("SUBMITTED", "已提交"),
    APPROVED("APPROVED", "已审核"),
    RECEIVED("RECEIVED", "已收货"),
    CLOSED("CLOSED", "已关闭");

    private final String code;
    private final String desc;

    PurchaseOrderStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static PurchaseOrderStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (PurchaseOrderStatusEnum e : values()) {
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