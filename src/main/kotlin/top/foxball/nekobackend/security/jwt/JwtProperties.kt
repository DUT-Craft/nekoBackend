package top.foxball.nekobackend.security.jwt

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component

@Component
@ConfigurationProperties(prefix = "security.jwt")
class JwtProperties {
    /** JWT 签名密钥。 */
    var secret: String = ""

    /** 签发方标识。 */
    var issuer: String = "NekoBackend"

    /** access token 有效期，单位秒。 */
    var accessTokenTtlSeconds: Long = 7200

    /**
     * 会话白名单条目在 access token 过期后仍保留的时长（刷新窗口），单位秒。
     * 令牌过期后仅在该窗口内允许调用 /auth/refresh 换新；登出/改密吊销不受此影响。
     * 默认 7 天，可通过 security.jwt.refresh-window-seconds 覆盖（缺省无需改 application.yaml）。
     */
    var refreshWindowSeconds: Long = 604800
}
