package com.wms.enums;

import lombok.Getter;

@Getter
public enum PickStatusEnum {

    CREATED("CREATED", "已创建"),
    PICKING("PICKING", "拣货中"),
    CHECKING("CHECKING", "校验中"),
    COMPLETED("COMPLETED", "已完成"),
    CANCELLED("CANCELLED", "已取消");

    private final String code;
    private final String desc;

    PickStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static PickStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (PickStatusEnum e : values()) {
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