package com.wms.config;

import com.wms.mapper.UserMapper;
import org.apache.shiro.authc.credential.CredentialsMatcher;
import org.apache.shiro.mgt.SecurityManager;
import org.apache.shiro.spring.security.interceptor.AuthorizationAttributeSourceAdvisor;
import org.apache.shiro.spring.web.ShiroFilterFactoryBean;
import org.apache.shiro.web.mgt.DefaultWebSecurityManager;
import org.springframework.aop.framework.autoproxy.DefaultAdvisorAutoProxyCreator;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.servlet.Filter;
import java.util.LinkedHashMap;
import java.util.Map;

@Configuration
@EnableScheduling
public class ShiroConfig {

    @Bean
    public CredentialsMatcher credentialsMatcher(ObjectProvider<UserMapper> userMapperProvider) {
        // 使用 ObjectProvider 延迟获取 UserMapper，避免 ShiroFilterFactoryBean 触发 MyBatis 过早初始化
        return new HybridCredentialsMatcher(userMapperProvider);
    }

    @Bean
    public MyShiroRealm myShiroRealm(CredentialsMatcher credentialsMatcher) {
        MyShiroRealm realm = new MyShiroRealm();
        realm.setCredentialsMatcher(credentialsMatcher);
        // Role and account changes apply to existing sessions on their next request.
        realm.setCachingEnabled(false);
        realm.setAuthenticationCachingEnabled(false);
        realm.setAuthorizationCachingEnabled(false);
        return realm;
    }

    @Bean
    public SecurityManager securityManager(MyShiroRealm myShiroRealm) {
        DefaultWebSecurityManager securityManager = new DefaultWebSecurityManager();
        securityManager.setRealm(myShiroRealm);
        return securityManager;
    }

    @Bean
    public ShiroFilterFactoryBean shiroFilterFactoryBean(
            SecurityManager securityManager,
            ObjectProvider<UserMapper> users,
            @Value("${springdoc.swagger-ui.enabled:true}") boolean swaggerEnabled) {
        ShiroFilterFactoryBean shiroFilter = new ShiroFilterFactoryBean();
        shiroFilter.setSecurityManager(securityManager);
        Map<String, Filter> filters = new LinkedHashMap<>();
        filters.put("authc", new CustomAuthcFilter(users));
        shiroFilter.setFilters(filters);

        Map<String, String> filterMap = new LinkedHashMap<>();
        filterMap.put("/api/user/login", "anon");
        filterMap.put("/api/user/logout", "anon");
        // 阶段2 任务1：刷脸登录与算法状态查询允许匿名，其余人脸接口均需登录
        filterMap.put("/api/face/challenge", "anon");
        filterMap.put("/api/face/login", "anon");
        filterMap.put("/api/face/status", "anon");
        if (swaggerEnabled) {
            filterMap.put("/swagger-ui.html", "anon");
            filterMap.put("/swagger-ui/**", "anon");
            filterMap.put("/v3/api-docs/**", "anon");
        }
        filterMap.put("/actuator/health", "anon");
        filterMap.put("/error", "anon");
        filterMap.put("/**", "authc");

        shiroFilter.setFilterChainDefinitionMap(filterMap);
        return shiroFilter;
    }

    /**
     * 开启 Shiro 注解支持（@RequiresPermissions 等）
     */
    @Bean
    public AuthorizationAttributeSourceAdvisor authorizationAttributeSourceAdvisor(SecurityManager securityManager) {
        AuthorizationAttributeSourceAdvisor advisor = new AuthorizationAttributeSourceAdvisor();
        advisor.setSecurityManager(securityManager);
        return advisor;
    }

    /**
     * 开启 AOP 代理支持（Shiro 注解依赖）
     */
    @Bean
    public DefaultAdvisorAutoProxyCreator defaultAdvisorAutoProxyCreator() {
        DefaultAdvisorAutoProxyCreator creator = new DefaultAdvisorAutoProxyCreator();
        creator.setProxyTargetClass(true);
        return creator;
    }
}
