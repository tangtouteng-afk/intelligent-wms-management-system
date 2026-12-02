package com.wms.controller;

import com.wms.common.Result;
import com.wms.service.GraphService;
import com.wms.service.GraphSyncService;
import com.wms.util.ShiroUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 阶段2 任务3：知识图谱接口。
 *
 * <p>与任务2同口径：全部接口在 Shiro 的 /** authc 之下，用户身份只从 session 取；
 * 图谱节点的 owner 属性在写入时固定为 session 用户，查询侧强制按 owner 过滤，
 * 因此无法通过改参数看到别人的图谱。</p>
 */
@Log4j2
@RestController
@RequestMapping("/api/graph")
@RequiredArgsConstructor
public class GraphController {

    private final GraphService graphService;
    private final GraphSyncService syncService;

    @GetMapping("/sync")
    public Result<Map<String, Object>> sync() {
        Long userId = currentUserId();
        return userId == null ? Result.error(401, "请先登录") : Result.success(syncService.state(userId));
    }

    /** Neo4j 连接状态、节点/关系/文档数量、度最高的实体 */
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        return Result.success(graphService.status(userId));
    }

    /** 子图查询：keyword 为空返回核心子图；depth 默认取配置 */
    @GetMapping("/subgraph")
    public Result<Map<String, Object>> subgraph(
            @RequestParam(value = "keyword", required = false) String keyword,
            @RequestParam(value = "depth", required = false, defaultValue = "0") int depth) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        return Result.success(graphService.subgraph(userId, keyword, depth));
    }

    /** 实体检索（搜索下拉、点选跳转） */
    @GetMapping("/entities")
    public Result<List<Map<String, Object>>> entities(
            @RequestParam(value = "keyword", required = false) String keyword) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        return Result.success(graphService.searchEntities(userId, keyword));
    }

    /** 用当前知识库全量重建图谱（补历史文档 / 调整抽取规则后使用） */
    @PostMapping("/rebuild")
    public Result<Map<String, Object>> rebuild() {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        try {
            Map<String, Object> data = syncService.rebuild(userId);
            return Result.success(String.valueOf(data.get("note")), data);
        } catch (Exception e) {
            log.error("重建图谱失败", e);
            return Result.error(500, "重建任务暂时无法创建，请稍后重试");
        }
    }

    private static Long currentUserId() {
        try {
            return ShiroUtils.getCurrentUserId();
        } catch (Exception e) {
            return null;
        }
    }
}
