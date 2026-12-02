package com.wms.enums;

import lombok.Getter;

@Getter
public enum PickApplicationStatusEnum {

    DRAFT("DRAFT", "草稿"),
    SUBMITTED("SUBMITTED", "已提交"),
    APPROVED("APPROVED", "已审核"),
    REJECTED("REJECTED", "已驳回"),
    PICKING("PICKING", "拣货中"),
    COMPLETED("COMPLETED", "已完成"),
    CANCELLED("CANCELLED", "已取消");

    private final String code;
    private final String desc;

    PickApplicationStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static PickApplicationStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (PickApplicationStatusEnum e : values()) {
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