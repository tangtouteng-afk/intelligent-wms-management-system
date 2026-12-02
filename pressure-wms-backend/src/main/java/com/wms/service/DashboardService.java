package com.wms.service;

import java.util.Map;

public interface DashboardService {
    Map<String, Object> getStats();

    /**
     * 获取待办事项数量
     */
    Map<String, Long> getTodoCounts();
}
