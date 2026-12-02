package com.wms.enums;

import lombok.Getter;

@Getter
public enum ResourceTypeEnum {

    MENU("menu", "菜单"),
    BUTTON("button", "按钮"),
    API("api", "接口");

    private final String code;
    private final String desc;

    ResourceTypeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static ResourceTypeEnum getByCode(String code) {
        if (code == null) return null;
        for (ResourceTypeEnum e : values()) {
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