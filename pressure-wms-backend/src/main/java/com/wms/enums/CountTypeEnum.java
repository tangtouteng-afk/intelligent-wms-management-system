package com.wms.enums;

import lombok.Getter;

@Getter
public enum CountTypeEnum {

    CYCLE("CYCLE", "循环盘点"),
    ANNUAL("ANNUAL", "年度盘点"),
    SPOT("SPOT", "临时抽盘");

    private final String code;
    private final String desc;

    CountTypeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static CountTypeEnum getByCode(String code) {
        if (code == null) return null;
        for (CountTypeEnum e : values()) {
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