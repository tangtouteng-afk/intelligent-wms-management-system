package com.wms.controller;

import com.wms.common.Result;
import com.wms.service.ChatService;
import com.wms.service.RagService;
import com.wms.util.ShiroUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 阶段2 任务2：私有知识库 + RAG 智能对话接口。
 *
 * <p>全部接口都走 Shiro authc（见 ShiroConfig 的 /** 规则），用户身份一律从
 * session 取，不信任请求体里的 userId；文件下载、删除、更新、重建索引都带属主校验。</p>
 *
 * <p>文件用 base64 JSON 传输，与任务1人脸模块保持一致，避免多部件表单/代理的兼容问题。</p>
 */
@Log4j2
@RestController
@RequestMapping("/api/rag")
@RequiredArgsConstructor
public class RagController {

    private final RagService ragService;
    private final ChatService chatService;

    /** 引擎状态、文档/分块数量、支持的文件类型，供演示与前端提示 */
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        return Result.success(ragService.status(userId));
    }

    /** 当前用户的文档列表（仅元数据） */
    @GetMapping("/documents")
    public Result<List<Map<String, Object>>> documents() {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        return Result.success(ragService.list(userId));
    }

    /** 上传并实时向量化 */
    @PostMapping("/upload")
    public Result<Map<String, Object>> upload(@RequestBody Map<String, Object> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        try {
            return Result.success("上传并向量化成功", ragService.upload(userId,
                    string(body.get("filename")), string(body.get("content")), string(body.get("note"))));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        } catch (Exception e) {
            log.error("知识库上传失败", e);
            return Result.error(500, "上传失败，请稍后重试");
        }
    }

    /** 下载原始文件（base64），按属主校验 */
    @PostMapping("/download")
    public Result<Map<String, Object>> download(@RequestBody Map<String, Object> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        Long id = toLong(body.get("id"));
        if (id == null) {
            return Result.error(400, "缺少文档 id");
        }
        Map<String, Object> data = ragService.download(userId, id);
        return data == null ? Result.error(404, "文档不存在或无权访问")
                : Result.success(data);
    }

    /** 更新：有新文件则重新抽取并实时重建向量；只传 note 表示仅改备注 */
    @PostMapping("/update")
    public Result<Map<String, Object>> update(@RequestBody Map<String, Object> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        Long id = toLong(body.get("id"));
        if (id == null) {
            return Result.error(400, "缺少文档 id");
        }
        try {
            Map<String, Object> data = ragService.update(userId, id,
                    string(body.get("filename")), string(body.get("content")), string(body.get("note")));
            return data == null ? Result.error(404, "文档不存在或无权修改") : Result.success("更新成功", data);
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        } catch (Exception e) {
            log.error("知识库更新失败", e);
            return Result.error(500, "更新失败，请稍后重试");
        }
    }

    /** 删除文档并级联清理向量 */
    @PostMapping("/delete")
    public Result<Integer> delete(@RequestBody Map<String, Object> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        Long id = toLong(body.get("id"));
        if (id == null) {
            return Result.error(400, "缺少文档 id");
        }
        int rows = ragService.delete(userId, id);
        return rows > 0 ? Result.success(rows) : Result.error(404, "文档不存在或无权删除");
    }

    /** 用当前向量引擎重建索引（切换 embedding 实现后必须执行） */
    @PostMapping("/reindex")
    public Result<Map<String, Object>> reindex(@RequestBody Map<String, Object> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        Long id = toLong(body.get("id"));
        if (id == null) {
            return Result.error(400, "缺少文档 id");
        }
        try {
            Map<String, Object> data = ragService.reindex(userId, id);
            return data == null ? Result.error(404, "文档不存在或无权操作")
                    : Result.success("索引已重建", data);
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        } catch (Exception e) {
            log.error("知识库重建索引失败", e);
            return Result.error(500, "重建失败，请稍后重试");
        }
    }

    /** 问答：mode = rag(纯向量) / graph(纯图谱) / hybrid(融合)，缺省 rag */
    @PostMapping("/chat")
    public Result<Map<String, Object>> chat(@RequestBody Map<String, Object> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        try {
            return Result.success(chatService.ask(userId,
                    string(body.get("sessionId")), string(body.get("question")),
                    string(body.get("mode"))));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        } catch (Exception e) {
            log.error("RAG 问答失败", e);
            return Result.error(500, "问答失败，请稍后重试");
        }
    }

    @GetMapping("/history")
    public Result<List<Map<String, Object>>> history(
            @RequestParam(value = "sessionId", required = false) String sessionId) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        return Result.success(chatService.history(userId, sessionId));
    }

    /** 历史会话列表：标题（首个提问）、问答轮次、最后更新时间，按时间倒序；q 可按问题/回答内容过滤 */
    @GetMapping("/sessions")
    public Result<List<Map<String, Object>>> sessions(
            @RequestParam(value = "q", required = false) String keyword,
            @RequestParam(value = "limit", defaultValue = "50") int limit) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        return Result.success(chatService.sessions(userId, keyword, limit));
    }

    @PostMapping("/history/clear")
    public Result<Integer> clearHistory(@RequestBody Map<String, Object> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        return Result.success(chatService.clear(userId, string(body.get("sessionId"))));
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

    private static Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof Number) {
            return ((Number) value).longValue();
        }
        try {
            return Long.parseLong(value.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
