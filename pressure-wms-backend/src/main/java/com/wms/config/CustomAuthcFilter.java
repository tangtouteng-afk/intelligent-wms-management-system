package com.wms.config;

import org.apache.shiro.subject.Subject;
import org.apache.shiro.web.filter.AccessControlFilter;

import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletResponse;

public class CustomAuthcFilter extends AccessControlFilter {

    private final org.springframework.beans.factory.ObjectProvider<com.wms.mapper.UserMapper> users;

    public CustomAuthcFilter(org.springframework.beans.factory.ObjectProvider<com.wms.mapper.UserMapper> users) {
        this.users = users;
    }

    @Override
    protected boolean isAccessAllowed(ServletRequest request, ServletResponse response, Object mappedValue) throws Exception {
        Subject subject = getSubject(request, response);
        if (subject == null || !subject.isAuthenticated()) return false;
        com.wms.entity.User user = (com.wms.entity.User) subject.getPrincipal();
        if (Integer.valueOf(1).equals(users.getObject().selectAccountStatus(user.getUserId()))) return true;
        subject.logout();
        return false;
    }

    @Override
    protected boolean onAccessDenied(ServletRequest request, ServletResponse response) throws Exception {
        HttpServletResponse httpResponse = (HttpServletResponse) response;
        httpResponse.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        httpResponse.setContentType("application/json;charset=UTF-8");
        httpResponse.getWriter().write("{\"code\":401,\"message\":\"未登录或会话过期\"}");
        return false;
    }
}
