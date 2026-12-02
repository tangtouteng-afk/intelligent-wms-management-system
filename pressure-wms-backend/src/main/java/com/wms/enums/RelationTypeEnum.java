package com.wms.enums;

import lombok.Getter;

@Getter
public enum RelationTypeEnum {

    PRODUCTION("PRODUCTION", "生产消耗"),
    ASSEMBLY("ASSEMBLY", "组装使用");

    private final String code;
    private final String desc;

    RelationTypeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static RelationTypeEnum getByCode(String code) {
        if (code == null) return null;
        for (RelationTypeEnum e : values()) {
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