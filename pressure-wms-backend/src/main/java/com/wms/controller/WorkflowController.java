package com.wms.controller;

import com.wms.common.Result;
import com.wms.service.WorkflowService;
import com.wms.util.ShiroUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 阶段2 加分项：工作流编排接口（DAG 定义 / 状态 / 执行）。
 *
 * <p>用户身份一律从 Shiro session 取，不接受请求体里的 userId，
 * 保证 Dify 分支也只带当前用户的私有资料。</p>
 */
@Log4j2
@RestController
@RequestMapping("/api/workflow")
@RequiredArgsConstructor
public class WorkflowController {

    private final WorkflowService workflowService;

    /** DAG 节点定义、执行引擎（本地 / Dify）、模型与图谱状态 */
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        return Result.success(workflowService.status(userId));
    }

    /** 跑一次编排：mode = auto / rag / graph / hybrid，缺省 auto */
    @PostMapping("/run")
    public Result<Map<String, Object>> run(@RequestBody Map<String, Object> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        try {
            return Result.success(workflowService.run(userId,
                    string(body.get("sessionId")), string(body.get("question")),
                    string(body.get("mode"))));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        } catch (Exception e) {
            log.error("工作流执行失败", e);
            return Result.error(500, "工作流执行失败，请稍后重试");
        }
    }

    private static Long currentUserId() {
        try {
            return ShiroUtils.getCurrentUserId();
        } catch (Exception e) {
            return null;
        }
    }

    private static String string(Object value) {
        return value == null ? null : value.toString();
    }
}
