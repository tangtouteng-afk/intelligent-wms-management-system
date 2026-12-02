package com.wms.config;

import com.wms.entity.Permission;
import com.wms.entity.Role;
import com.wms.entity.User;
import com.wms.mapper.PermissionMapper;
import com.wms.mapper.RoleMapper;
import com.wms.mapper.UserMapper;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authc.AuthenticationException;
import org.apache.shiro.authc.AuthenticationInfo;
import org.apache.shiro.authc.AuthenticationToken;
import org.apache.shiro.authc.LockedAccountException;
import org.apache.shiro.authc.SimpleAuthenticationInfo;
import org.apache.shiro.authc.UnknownAccountException;
import org.apache.shiro.authz.AuthorizationInfo;
import org.apache.shiro.authz.SimpleAuthorizationInfo;
import org.apache.shiro.cache.Cache;
import org.apache.shiro.cache.CacheManager;
import org.apache.shiro.realm.AuthorizingRealm;
import org.apache.shiro.subject.PrincipalCollection;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Log4j2
public class MyShiroRealm extends AuthorizingRealm {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private RoleMapper roleMapper;

    @Autowired
    private PermissionMapper permissionMapper;

    @Override
    protected Object getAuthorizationCacheKey(PrincipalCollection principals) {
        Object primary = principals != null ? principals.getPrimaryPrincipal() : null;
        if (primary instanceof User) {
            Long userId = ((User) primary).getUserId();
            if (userId != null) {
                return String.valueOf(userId);
            }
        }
        return super.getAuthorizationCacheKey(principals);
    }

    /**
     * 主动驱逐指定用户的授权缓存（角色变更、禁用账号时调用）。
     */
    public void evictAuthorizationCache(Long userId) {
        if (userId == null) {
            return;
        }
        Cache<Object, AuthorizationInfo> cache = getAuthorizationCache();
        if (cache != null) {
            cache.remove(String.valueOf(userId));
        }
    }

    /**
     * 主动驱逐全部用户的授权缓存（角色权限矩阵变更或删除角色时调用）。
     */
    public void evictAllAuthorizationCache() {
        CacheManager manager = getCacheManager();
        if (manager instanceof RedisShiroCacheManager) {
            String cacheName = getAuthorizationCacheName();
            ((RedisShiroCacheManager) manager).evictNamespace(cacheName != null ? cacheName : "wmsAuthorizationCache");
            return;
        }
        Cache<Object, AuthorizationInfo> cache = getAuthorizationCache();
        if (cache != null) {
            cache.clear();
        }
    }

    /**
     * 授权：获取用户的角色和权限
     */
    @Override
    protected AuthorizationInfo doGetAuthorizationInfo(PrincipalCollection principals) {
        User user = (User) principals.getPrimaryPrincipal();
        if (user == null) {
            return null;
        }

        List<Role> roles = roleMapper.selectByUserId(user.getUserId());
        List<Permission> permissions = permissionMapper.selectByUserId(user.getUserId());

        SimpleAuthorizationInfo info = new SimpleAuthorizationInfo();
        Set<String> roleSet = new HashSet<>();
        for (Role role : roles) {
            roleSet.add(role.getRoleCode());
        }
        info.setRoles(roleSet);

        Set<String> permSet = new HashSet<>();
        for (Permission perm : permissions) {
            permSet.add(perm.getPermCode());
        }
        info.setStringPermissions(permSet);

        return info;
    }

    /**
     * 认证：加载用户与存储的密码哈希，交由 HybridCredentialsMatcher 完成加盐验证与透明升级
     */
    @Override
    protected AuthenticationInfo doGetAuthenticationInfo(AuthenticationToken token) throws AuthenticationException {
        String username = (String) token.getPrincipal();

        User user = userMapper.selectByUsername(username);
        if (user == null) {
            throw new UnknownAccountException("用户名不存在");
        }

        if (user.getStatus() == null || user.getStatus() != 1) {
            throw new LockedAccountException("账号已被禁用");
        }

        return new SimpleAuthenticationInfo(
                user,
                user.getPassword(),
                getName()
        );
    }
}
