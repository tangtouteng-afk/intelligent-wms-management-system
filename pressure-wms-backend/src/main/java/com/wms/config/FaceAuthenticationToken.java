package com.wms.config;

import org.apache.shiro.authc.UsernamePasswordToken;

/**
 * 人脸登录专用令牌。
 *
 * <p>刷脸校验由 FaceEngine 在调用 subject.login() 之前完成，
 * 因此这里不携带密码，凭据比对交给 HybridCredentialsMatcher 直接放行。
 * principal 仍为 username，可完全复用现有 MyShiroRealm 的查库与授权逻辑。</p>
 *
 * <p><b>必须继承 UsernamePasswordToken</b>：Shiro 的 AuthenticatingRealm
 * 默认只 supports(UsernamePasswordToken)，自定义类型会被判为「无 Realm 支持」而登录失败。
 * 继承后无需改动 MyShiroRealm 一行代码。</p>
 */
public class FaceAuthenticationToken extends UsernamePasswordToken {

    private static final long serialVersionUID = 1L;

    public FaceAuthenticationToken(String username) {
        // 凭据留空：HybridCredentialsMatcher 对本类型直接放行，不会去做 MD5 比对
        super(username, "");
    }
}
