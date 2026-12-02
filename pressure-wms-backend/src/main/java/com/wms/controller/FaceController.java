package com.wms.controller;

import com.wms.common.Result;
import com.wms.config.FaceAuthenticationToken;
import com.wms.entity.User;
import com.wms.face.FaceEngine;
import com.wms.face.FaceCaptureException;
import com.wms.face.FaceProperties;
import com.wms.mapper.UserMapper;
import com.wms.service.FaceService;
import com.wms.service.LivenessService;
import com.wms.util.ShiroUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authc.AuthenticationException;
import org.apache.shiro.subject.Subject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 阶段2 任务1：人脸识别登录与信息管理接口。
 *
 * <p>安全约定：前端只与 8080 交互；注册 / 查询 / 更新 / 删除的用户身份
 * 一律从 Shiro session 取（ShiroUtils），不信任请求体里的 userId；
 * 只有 /login 是匿名接口，且只返回 token 等登录态，不返回人脸数据。</p>
 */
@Log4j2
@RestController
@RequestMapping("/api/face")
@RequiredArgsConstructor
public class FaceController {

    private final FaceService faceService;
    private final FaceEngine faceEngine;
    private final FaceProperties faceProperties;
    private final UserMapper userMapper;
    private final LivenessService liveness;

    @PostMapping("/challenge")
    public Result<Map<String, Object>> challenge() {
        if (!faceProperties.isLivenessEnabled()) return Result.error(400, "未启用活体验证");
        try {
            return Result.success(liveness.begin(SecurityUtils.getSubject().getSession().getId().toString()));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    /** 刷脸登录（匿名）：1:N 比对成功后签发与密码登录相同的 Shiro session */
    @PostMapping("/login")
    public Result<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        try {
            FaceService.Match match;
            if (faceProperties.isLivenessEnabled()) {
                String ticket = body.get("challengeId");
                if (ticket == null || ticket.isEmpty()) {
                    return loginFailure(401, "请先完成活体验证", "CHALLENGE_REQUIRED", false);
                }
                org.apache.shiro.session.Session session = SecurityUtils.getSubject().getSession(false);
                if (session == null) return loginFailure(401, "验证已失效", "CHALLENGE_REQUIRED", false);
                LivenessService.Step step = liveness.advance(session.getId().toString(), ticket, body.get("image"));
                if (step.progress != null) return Result.success(step.progress);
                match = faceService.matchVector(step.feature);
            } else {
                match = faceService.matchAny(body.get("image"));
            }
            if (match.getUserId() == null) {
                return loginFailure(401, "人脸未识别，请先注册或改用账号密码登录", "NO_MATCH", !faceProperties.isLivenessEnabled());
            }
            User user = userMapper.selectById(match.getUserId());
            if (user == null || user.getStatus() == null || user.getStatus() != 1) {
                return loginFailure(401, "该账号不存在或已被禁用", "ACCOUNT_UNAVAILABLE", false);
            }

            Subject subject = SecurityUtils.getSubject();
            subject.login(new FaceAuthenticationToken(user.getUsername()));
            String sessionId = subject.getSession().getId().toString();
            userMapper.updateLastLoginTime(user.getUserId());

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("token", sessionId);
            result.put("userId", user.getUserId());
            result.put("username", user.getUsername());
            result.put("realName", user.getRealName());
            result.put("score", match.getScore());
            log.info("刷脸登录成功 userId={}, username={}", user.getUserId(), user.getUsername());
            return Result.success("刷脸登录成功", result);
        } catch (FaceCaptureException e) {
            return loginFailure(401, e.getMessage(), e.getReason(), true);
        } catch (IllegalArgumentException e) {
            return loginFailure(400, e.getMessage(), "INVALID_INPUT_OR_ENGINE", false);
        } catch (AuthenticationException e) {
            return loginFailure(401, "登录失败：" + e.getMessage(), "AUTH_FAILED", false);
        }
    }

    private static Result<Map<String, Object>> loginFailure(int code, String message,
                                                            String reason, boolean retryable) {
        Result<Map<String, Object>> result = Result.error(code, message);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("reason", reason);
        data.put("retryable", retryable);
        result.setData(data);
        return result;
    }

    /** 注册人脸：绑定当前登录用户 */
    @PostMapping("/register")
    public Result<Map<String, Object>> register(@RequestBody Map<String, String> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录后再注册人脸");
        }
        try {
            return Result.success("人脸注册成功",
                    faceService.register(userId, body.get("image"), body.get("note")));
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    /** 1:1 验证当前登录用户 */
    @PostMapping("/verify")
    public Result<Map<String, Object>> verify(@RequestBody Map<String, String> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        try {
            double score = faceService.verify(userId, body.get("image"));
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("matched", score >= faceProperties.getSimilarityThreshold());
            data.put("score", score);
            data.put("threshold", faceProperties.getSimilarityThreshold());
            return Result.success(data);
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    /** 当前用户的人脸记录（不含特征向量、不含原图） */
    @GetMapping("/records")
    public Result<List<Map<String, Object>>> records() {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        return Result.success(faceService.list(userId));
    }

    /** 重新采集：替换指定记录的特征向量 */
    @PostMapping("/update")
    public Result<Boolean> update(@RequestBody Map<String, Object> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        Long id = toLong(body.get("id"));
        if (id == null) {
            return Result.error(400, "缺少记录 id");
        }
        try {
            boolean ok = faceService.update(userId, id,
                    (String) body.get("image"), (String) body.get("note"));
            return ok ? Result.success(true) : Result.error(404, "记录不存在或无权修改");
        } catch (IllegalArgumentException e) {
            return Result.error(400, e.getMessage());
        }
    }

    /** 删除：不传 id 表示清空当前用户全部人脸 */
    @PostMapping("/delete")
    public Result<Integer> delete(@RequestBody Map<String, Object> body) {
        Long userId = currentUserId();
        if (userId == null) {
            return Result.error(401, "请先登录");
        }
        Long id = toLong(body.get("id"));
        if (body.containsKey("id") && id == null) {
            return Result.error(400, "记录 id 必须是正整数");
        }
        if (id == null && !Boolean.TRUE.equals(body.get("all"))) {
            return Result.error(400, "清空人脸记录需要明确指定 all=true");
        }
        return Result.success(faceService.delete(userId, id));
    }

    /** 算法模式与配置，供演示与前端提示；不含任何隐私数据 */
    @GetMapping("/status")
    public Result<Map<String, Object>> status() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("mode", faceEngine.mode());
        data.putAll(faceEngine.details());
        data.put("livenessEnabled", faceProperties.isLivenessEnabled());
        data.put("livenessReady", liveness.ready());
        data.put("livenessMode", faceProperties.isLivenessEnabled() ? "passive" : "disabled");
        data.put("challengeSeconds", liveness.seconds());
        data.put("threshold", faceProperties.getSimilarityThreshold());
        data.put("maxSamplesPerUser", faceProperties.getMaxSamplesPerUser());
        data.put("notice", "mock".equals(faceEngine.mode()) || "local-fallback".equals(faceEngine.mode())
                ? "当前为联调占位实现（同一张图片才匹配）；请按 docs/stage2/MODELS.md 放置 ONNX 模型以启用真实识别"
                : "local 为 ONNX Runtime Java 全内嵌推理：YuNet 检测人脸 + 五点对齐 + SFace 特征，摄像头抓拍可直接识别");
        Long userId = currentUserId();
        data.put("myRecordCount", userId == null ? null : faceService.list(userId).size());
        return Result.success(data);
    }

    private static Long currentUserId() {
        try {
            return ShiroUtils.getCurrentUserId();
        } catch (Exception e) {
            return null;
        }
    }

    private static Long toLong(Object value) {
        if (value == null) {
            return null;
        }
        try {
            long id = Long.parseLong(value.toString());
            return id > 0 ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
