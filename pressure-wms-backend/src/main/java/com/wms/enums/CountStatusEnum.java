package com.wms.enums;

import lombok.Getter;

@Getter
public enum CountStatusEnum {

    CREATED("CREATED", "已创建"),
    COUNTING("COUNTING", "盘点中"),
    REVIEW("REVIEW", "待复盘"),
    COMPLETED("COMPLETED", "已完成"),
    CANCELLED("CANCELLED", "已作废");

    private final String code;
    private final String desc;

    CountStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static CountStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (CountStatusEnum e : values()) {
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
