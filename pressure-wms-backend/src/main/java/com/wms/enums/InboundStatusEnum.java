package com.wms.enums;

import lombok.Getter;

@Getter
public enum InboundStatusEnum {

    DRAFT("DRAFT", "草稿"),
    QC_PENDING("QC_PENDING", "待检验"),
    QC_PASS("QC_PASS", "检验合格"),
    QC_REJECT("QC_REJECT", "检验不合格"),
    STORED("STORED", "已入库"),
    CANCELLED("CANCELLED", "已作废");  // ← 新增

    private final String code;
    private final String desc;

    InboundStatusEnum(String code, String desc) {
        this.code = code;
        this.desc = desc;
    }

    public static InboundStatusEnum getByCode(String code) {
        if (code == null) return null;
        for (InboundStatusEnum e : values()) {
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