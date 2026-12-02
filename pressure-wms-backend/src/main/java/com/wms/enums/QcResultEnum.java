package com.wms.enums;

import lombok.Getter;

@Getter
public enum QcResultEnum {

    PASS("PASS", "合格"),
    REJECT("REJECT", "不合格"),
    CONDITIONAL("CONDITIONAL", "有条件接收");

    private final String code;
    private final String desc;

    QcResultEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static QcResultEnum getByCode(String code) {
        if (code == null) return null;
        for (QcResultEnum e : values()) {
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