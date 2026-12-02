package com.wms.service.trace;

import com.wms.entity.PickApplication;

/** 追溯字段清洗及历史工单字段兼容规则。 */
public final class TraceValues {
    private TraceValues() { }

    public static boolean notBlank(String s) {
        return s != null && !s.trim().isEmpty();
    }

    public static String trimMax(String s, int maxLen) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.length() <= maxLen ? t : t.substring(0, maxLen);
    }

    public static String resolveWorkOrderNo(PickApplication app) {
        if (app == null) {
            return null;
        }
        if (notBlank(app.getProdWorkOrderNo())) {
            return app.getProdWorkOrderNo().trim();
        }
        if (notBlank(app.getWorkOrderNo()) && app.getWorkOrderNo().trim().toUpperCase().startsWith("WO")) {
            return app.getWorkOrderNo().trim();
        }
        return null;
    }
}
