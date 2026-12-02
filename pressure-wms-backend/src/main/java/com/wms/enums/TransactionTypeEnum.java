package com.wms.enums;

import lombok.Getter;

@Getter
public enum TransactionTypeEnum {

    IN("IN", "入库"),
    OUT("OUT", "出库"),
    ADJUST("ADJUST", "库存调整"),
    LOCK("LOCK", "锁定"),
    UNLOCK("UNLOCK", "解锁");

    private final String code;
    private final String desc;

    TransactionTypeEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static TransactionTypeEnum getByCode(String code) {
        if (code == null) return null;
        for (TransactionTypeEnum e : values()) {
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