package com.wms.config;

import com.wms.entity.User;
import com.wms.mapper.UserMapper;
import com.wms.util.PasswordUtils;
import lombok.extern.log4j.Log4j2;
import org.apache.shiro.authc.AuthenticationInfo;
import org.apache.shiro.authc.AuthenticationToken;
import org.apache.shiro.authc.credential.CredentialsMatcher;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 混合安全凭据匹配器：
 * <ul>
 *   <li>人脸登录（{@link FaceAuthenticationToken}）已由活体+特征引擎完成核验，直接放行并复用统一 Shiro Session；</li>
 *   <li>密码登录委托 {@link PasswordUtils} 支持 PBKDF2 加盐哈希校验与存量旧版 MD5 兼容校验；</li>
 *   <li>存量 MD5 账号登录成功后自动透明升级（Rehash-on-Login）为随机盐 PBKDF2 哈希写回数据库。</li>
 * </ul>
 */
@Log4j2
public class HybridCredentialsMatcher implements CredentialsMatcher {

    private final ObjectProvider<UserMapper> userMapperProvider;
    private final UserMapper directUserMapper;

    public HybridCredentialsMatcher() {
        this.userMapperProvider = null;
        this.directUserMapper = null;
    }

    public HybridCredentialsMatcher(ObjectProvider<UserMapper> userMapperProvider) {
        this.userMapperProvider = userMapperProvider;
        this.directUserMapper = null;
    }

    public HybridCredentialsMatcher(UserMapper directUserMapper) {
        this.userMapperProvider = null;
        this.directUserMapper = directUserMapper;
    }

    @Override
    public boolean doCredentialsMatch(AuthenticationToken token, AuthenticationInfo info) {
        if (token instanceof FaceAuthenticationToken) {
            return true;
        }
        if (token == null || info == null) {
            return false;
        }

        Object tokenCreds = token.getCredentials();
        String rawPassword = tokenCreds instanceof char[]
                ? new String((char[]) tokenCreds)
                : (tokenCreds == null ? null : tokenCreds.toString());
        Object infoCreds = info.getCredentials();
        String storedHash = infoCreds == null ? null : infoCreds.toString();

        if (!PasswordUtils.matches(rawPassword, storedHash)) {
            return false;
        }

        if (PasswordUtils.needsUpgrade(storedHash)) {
            upgradeLegacyHashIfPossible(info, rawPassword);
        }
        return true;
    }

    private void upgradeLegacyHashIfPossible(AuthenticationInfo info, String rawPassword) {
        Object primary = info.getPrincipals() == null ? null : info.getPrincipals().getPrimaryPrincipal();
        if (!(primary instanceof User)) {
            return;
        }
        User user = (User) primary;
        UserMapper mapper = directUserMapper != null ? directUserMapper
                : (userMapperProvider != null ? userMapperProvider.getIfAvailable() : null);
        if (mapper == null || user.getUserId() == null) {
            return;
        }
        try {
            String upgraded = PasswordUtils.encode(rawPassword);
            mapper.updatePasswordById(user.getUserId(), upgraded);
            user.setPassword(upgraded);
            log.info("存量 MD5 密码已透明升级为 PBKDF2 加盐哈希，userId={}", user.getUserId());
        } catch (Exception e) {
            log.warn("存量密码透明升级写回失败（不影响本次登录），userId={}: {}", user.getUserId(), e.getMessage());
        }
    }
}
