package com.wms.security;

import com.wms.controller.CountController;
import com.wms.service.CountService;
import org.apache.shiro.SecurityUtils;
import org.apache.shiro.authc.*;
import org.apache.shiro.authz.*;
import org.apache.shiro.mgt.DefaultSecurityManager;
import org.apache.shiro.realm.AuthorizingRealm;
import org.apache.shiro.spring.security.interceptor.AuthorizationAttributeSourceAdvisor;
import org.apache.shiro.subject.PrincipalCollection;
import org.apache.shiro.util.ThreadContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;

import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CountAuthorizationTest {
    private final CountService service = mock(CountService.class);
    private DefaultSecurityManager manager;

    private CountController login(String permission) {
        AuthorizingRealm realm = new AuthorizingRealm() {
            @Override protected AuthorizationInfo doGetAuthorizationInfo(PrincipalCollection p) {
                SimpleAuthorizationInfo info = new SimpleAuthorizationInfo();
                info.addStringPermission(permission);
                return info;
            }
            @Override protected AuthenticationInfo doGetAuthenticationInfo(AuthenticationToken token) {
                return new SimpleAuthenticationInfo(token.getPrincipal(), "password", getName());
            }
        };
        manager = new DefaultSecurityManager(realm);
        var subject = new org.apache.shiro.subject.Subject.Builder(manager).buildSubject();
        ThreadContext.bind(subject);
        subject.login(new UsernamePasswordToken("operator", "password"));
        AuthorizationAttributeSourceAdvisor advisor = new AuthorizationAttributeSourceAdvisor();
        advisor.setSecurityManager(manager);
        ProxyFactory factory = new ProxyFactory(new CountController(service));
        factory.setProxyTargetClass(true);
        factory.addAdvisor(advisor);
        return (CountController) factory.getProxy();
    }

    @AfterEach void cleanup() {
        ThreadContext.unbindSubject();
        if (manager != null) manager.destroy();
        SecurityUtils.setSecurityManager(null);
    }

    @Test void stockReaderCannotInvokeAnyCountWriteOperation() {
        CountController controller = login("inventory:stock:query");
        assertThrows(UnauthorizedException.class, () -> controller.create(null));
        assertThrows(UnauthorizedException.class, () -> controller.update(null));
        assertThrows(UnauthorizedException.class, () -> controller.delete(1L));
        assertThrows(UnauthorizedException.class, () -> controller.cancel(1L, "撤销"));
        assertThrows(UnauthorizedException.class, () -> controller.start(1L));
        assertThrows(UnauthorizedException.class, () -> controller.inputActual(1L, List.of()));
        assertThrows(UnauthorizedException.class, () -> controller.review(1L, "PASS", "复核"));
        assertThrows(UnauthorizedException.class, () -> controller.complete(1L));
        verifyNoInteractions(service);
        controller.detail(1L);
        verify(service).getCountDetail(1L);
    }

    @Test void recorderCannotApproveAndReviewerCanComplete() {
        CountController recorder = login("inventory:count:input");
        recorder.start(1L);
        assertThrows(UnauthorizedException.class, () -> recorder.complete(1L));
        verify(service).startCount(1L);
        ThreadContext.unbindSubject();
        manager.destroy();
        CountController reviewer = login("inventory:count:review");
        reviewer.complete(1L);
        verify(service).completeCount(1L);
    }
}
