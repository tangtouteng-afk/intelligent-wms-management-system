package com.wms.util;

import com.wms.config.FaceAuthenticationToken;
import com.wms.config.HybridCredentialsMatcher;
import com.wms.entity.User;
import com.wms.mapper.UserMapper;
import org.apache.shiro.authc.SimpleAuthenticationInfo;
import org.apache.shiro.authc.UsernamePasswordToken;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class PasswordSecurityTest {

    @Test
    void pbkdf2UsesRandomSaltPerEncodeAndVerifiesCorrectly() {
        String h1 = PasswordUtils.encode("123456");
        String h2 = PasswordUtils.encode("123456");

        assertTrue(h1.startsWith(PasswordUtils.PREFIX));
        assertTrue(h2.startsWith(PasswordUtils.PREFIX));
        assertNotEquals(h1, h2, "随机盐应使相同明文每次生成不同密文");

        assertTrue(PasswordUtils.matches("123456", h1));
        assertTrue(PasswordUtils.matches("123456", h2));
        assertFalse(PasswordUtils.matches("wrong-pwd", h1));
        assertFalse(PasswordUtils.needsUpgrade(h1));
    }

    @Test
    void legacyMd5IsAcceptedAndTransparentlyRehashedOnShiroLogin() {
        // 123456 的标准 32 位十六进制 MD5
        String legacyMd5 = "e10adc3949ba59abbe56e057f20f883e";
        assertTrue(PasswordUtils.needsUpgrade(legacyMd5));
        assertTrue(PasswordUtils.matches("123456", legacyMd5));
        assertFalse(PasswordUtils.matches("654321", legacyMd5));

        UserMapper userMapper = mock(UserMapper.class);
        HybridCredentialsMatcher matcher = new HybridCredentialsMatcher(userMapper);

        User user = new User();
        user.setUserId(42L);
        user.setUsername("demo_a");
        user.setPassword(legacyMd5);

        SimpleAuthenticationInfo authInfo = new SimpleAuthenticationInfo(user, legacyMd5, "realm");
        UsernamePasswordToken wrongToken = new UsernamePasswordToken("demo_a", "wrong");
        assertFalse(matcher.doCredentialsMatch(wrongToken, authInfo));
        verify(userMapper, never()).updatePasswordById(anyLong(), anyString());

        UsernamePasswordToken validToken = new UsernamePasswordToken("demo_a", "123456");
        assertTrue(matcher.doCredentialsMatch(validToken, authInfo));

        ArgumentCaptor<String> newHashCaptor = ArgumentCaptor.forClass(String.class);
        verify(userMapper, times(1)).updatePasswordById(eq(42L), newHashCaptor.capture());
        String upgradedHash = newHashCaptor.getValue();
        assertTrue(upgradedHash.startsWith(PasswordUtils.PREFIX));
        assertTrue(PasswordUtils.matches("123456", upgradedHash));

        // 刷脸 Token 依然直接放行
        assertTrue(matcher.doCredentialsMatch(new FaceAuthenticationToken("demo_a"), authInfo));
    }
}
