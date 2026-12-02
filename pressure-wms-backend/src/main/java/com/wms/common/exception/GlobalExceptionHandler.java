package com.wms.common.exception;

import com.wms.common.Result;
import lombok.extern.log4j.Log4j2;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.validation.BindException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import javax.validation.ConstraintViolationException;
import org.apache.shiro.authz.AuthorizationException;
import org.apache.shiro.authz.UnauthorizedException;
import java.util.stream.Collectors;

@Log4j2
@RestControllerAdvice
public class GlobalExceptionHandler {

    /**
     * 业务异常 - 直接返回错误消息
     */
    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusinessException(BusinessException e) {
        log.warn("业务异常：{}", e.getMessage());
        return Result.error(400, e.getMessage());
    }

    /**
     * 参数校验异常（@Valid 校验失败）
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleMethodArgumentNotValidException(MethodArgumentNotValidException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("参数校验失败：{}", message);
        return Result.error(400, message);
    }

    /**
     * 参数绑定异常
     */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBindException(BindException e) {
        String message = e.getBindingResult().getFieldErrors().stream()
                .map(error -> error.getField() + ": " + error.getDefaultMessage())
                .collect(Collectors.joining("; "));
        log.warn("参数绑定失败：{}", message);
        return Result.error(400, message);
    }

    /**
     * 约束违反异常
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public Result<Void> handleConstraintViolationException(ConstraintViolationException e) {
        String message = e.getConstraintViolations().stream()
                .map(violation -> violation.getMessage())
                .collect(Collectors.joining("; "));
        log.warn("约束校验失败：{}", message);
        return Result.error(400, message);
    }

    /**
     * 数据库重复键异常（比如唯一索引冲突）
     */
    @ExceptionHandler(DuplicateKeyException.class)
    public Result<Void> handleDuplicateKeyException(DuplicateKeyException e) {
        String message = extractDuplicateKeyMessage(e.getMessage());
        log.warn("数据重复：{}", message);
        return Result.error(409, message);
    }

    /**
     * 数据库完整性约束异常（外键、非空等）
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public Result<Void> handleDataIntegrityViolationException(DataIntegrityViolationException e) {
        String message = extractConstraintMessage(e);
        log.warn("数据完整性约束违反：{}", message);
        return Result.error(400, message);
    }

    /**
     * 其他数据库异常
     */
    @ExceptionHandler(DataAccessException.class)
    public Result<Void> handleDataAccessException(DataAccessException e) {
        String message = e.getMostSpecificCause().getMessage();
        log.error("数据库异常：{}", message, e);
        return Result.error(500, "数据库操作失败，请稍后重试");
    }

    /**
     * 其他未捕获异常
     */
    @ExceptionHandler(Exception.class)
    public Result<Void> handleException(Exception e) {
        log.error("系统异常：", e);
        return Result.error(500, "系统内部异常，请稍后重试");
    }

    // ==================== 辅助方法 ====================

    /**
     * 从异常信息中提取友好提示
     */
    private String extractConstraintMessage(DataIntegrityViolationException e) {
        Throwable cause = e.getMostSpecificCause();
        String msg = cause.getMessage();

        // 外键约束
        if (msg.contains("foreign key constraint fails")) {
            return "操作失败：关联数据不存在或被其他数据引用，请检查关联数据";
        }

        // 非空约束
        if (msg.contains("cannot be null")) {
            String columnName = extractColumnName(msg);
            return "字段 '" + columnName + "' 不能为空，请填写完整信息";
        }

        // 唯一约束
        if (msg.contains("Duplicate entry")) {
            return "操作失败：数据重复，该值已存在";
        }

        // 其他
        return "数据操作失败：" + msg;
    }

    /**
     * 提取重复键异常中的关键信息
     */
    private String extractDuplicateKeyMessage(String msg) {
        if (msg.contains("Duplicate entry")) {
            // 尝试提取重复的值
            int start = msg.indexOf("'") + 1;
            int end = msg.indexOf("'", start);
            if (start > 0 && end > start) {
                return "数据重复：'" + msg.substring(start, end) + "' 已存在";
            }
            return "数据重复，请检查唯一字段";
        }
        return msg;
    }

    /**
     * 从SQL错误中提取字段名
     */
    private String extractColumnName(String msg) {
        // 匹配 Column 'xxx' 模式
        int start = msg.indexOf("'");
        if (start != -1) {
            int end = msg.indexOf("'", start + 1);
            if (end != -1) {
                return msg.substring(start + 1, end);
            }
        }
        return "未知字段";
    }

    @ExceptionHandler({AuthorizationException.class, UnauthorizedException.class})
    public Result<Void> handleAuthorizationException() {
        return Result.error(403, "您没有权限执行此操作");
    }
}