package com.wms.enums;

import lombok.Getter;

@Getter
public enum ReviewStatusEnum {

    PENDING("PENDING", "待复盘"),
    PASS("PASS", "确认通过"),
    FAIL("FAIL", "确认差异");

    private final String code;
    private final String desc;

    ReviewStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static ReviewStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (ReviewStatusEnum e : values()) {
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