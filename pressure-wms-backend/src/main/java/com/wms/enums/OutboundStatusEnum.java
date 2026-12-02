package com.wms.enums;

import lombok.Getter;

@Getter
public enum OutboundStatusEnum {

    DRAFT("DRAFT", "草稿"),
    OUTBOUND("OUTBOUND", "已出库"),
    COMPLETED("COMPLETED", "已完成");

    private final String code;
    private final String desc;

    OutboundStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static OutboundStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (OutboundStatusEnum e : values()) {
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