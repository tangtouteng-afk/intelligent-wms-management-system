package com.wms.enums;

import lombok.Getter;

@Getter
public enum CheckStatusEnum {

    PENDING("PENDING", "待校验"),
    PASS("PASS", "通过"),
    FAIL("FAIL", "不通过");

    private final String code;
    private final String desc;

    CheckStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static CheckStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (CheckStatusEnum e : values()) {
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