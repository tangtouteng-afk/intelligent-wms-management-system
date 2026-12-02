package com.wms.enums;

import lombok.Getter;

@Getter
public enum OutboundTypeEnum {

    SALE("SALE", "销售出库"),
    PICK("PICK", "领料出库"),
    RETURN("RETURN", "退货出库");

    private final String code;
    private final String desc;

    OutboundTypeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static OutboundTypeEnum getByCode(String code) {
        if (code == null) return null;
        for (OutboundTypeEnum e : values()) {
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