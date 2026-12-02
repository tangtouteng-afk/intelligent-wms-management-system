package com.wms.controller;

import com.wms.common.Result;
import com.wms.service.DashboardService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@RequiredArgsConstructor
public class DashboardController {

    private final DashboardService dashboardService;

    /**
     * 获取首页统计数据
     */
    @GetMapping("/stats")
    public Result<Map<String, Object>> getStats() {
        return Result.success(dashboardService.getStats());
    }

    /**
     * 获取待办事项数量
     */
    @GetMapping("/todo-counts")
    public Result<Map<String, Long>> getTodoCounts() {
        return Result.success(dashboardService.getTodoCounts());
    }
}