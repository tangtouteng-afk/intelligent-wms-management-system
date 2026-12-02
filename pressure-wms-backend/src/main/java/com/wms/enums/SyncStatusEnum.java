package com.wms.enums;

import lombok.Getter;

@Getter
public enum SyncStatusEnum {

    PENDING("PENDING", "待同步"),
    SYNCED("SYNCED", "已同步"),
    FAILED("FAILED", "同步失败");

    private final String code;
    private final String desc;

    SyncStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static SyncStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (SyncStatusEnum e : values()) {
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