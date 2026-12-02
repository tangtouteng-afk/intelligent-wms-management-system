package com.wms.util;

import com.wms.entity.User;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.subject.Subject;

/**
 * Shiro 工具类
 */
public class ShiroUtils {

    /**
     * 获取当前登录用户
     */
    public static User getCurrentUser() {
        Subject subject = SecurityUtils.getSubject();
        if (subject.getPrincipal() == null) {
            return null;
        }
        return (User) subject.getPrincipal();
    }

    /**
     * 获取当前用户ID
     */
    public static Long getCurrentUserId() {
        User user = getCurrentUser();
        return user == null ? null : user.getUserId();
    }

    /**
     * 判断是否已登录
     */
    public static boolean isAuthenticated() {
        return SecurityUtils.getSubject().isAuthenticated();
    }
}