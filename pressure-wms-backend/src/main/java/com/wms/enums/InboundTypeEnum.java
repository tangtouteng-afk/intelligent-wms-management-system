package com.wms.enums;

import lombok.Getter;

@Getter
public enum InboundTypeEnum {

    PURCHASE("PURCHASE", "采购入库"),
    PRODUCTION("PRODUCTION", "生产入库"),
    RETURN("RETURN", "退货入库");

    private final String code;
    private final String desc;

    InboundTypeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static InboundTypeEnum getByCode(String code) {
        if (code == null) return null;
        for (InboundTypeEnum e : values()) {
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