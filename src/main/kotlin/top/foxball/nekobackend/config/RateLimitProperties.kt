package top.foxball.nekobackend.config

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.stereotype.Component
import java.time.Duration
import kotlin.jvm.Volatile

/**
 * 基于 IP 的令牌桶限流配置。
 *
 * 启动时由 `application.yaml` 以 `${...}` 占位符绑定到环境变量文件（.env），
 * 与项目内其它配置（JWT、Mail、OkHttp 等）保持一致的注入方式。
 *
 * 字段标记为 [@Volatile][Volatile]：[top.foxball.nekobackend.security.ratelimit.RateLimitFilter]
 * 在请求线程读取，而管理员接口（`RateLimitAdminController`）会在另一线程写入，
 * volatile 保证运行期间动态更新对所有线程立即可见。
 */
@Component
@ConfigurationProperties(prefix = "neko.ratelimit")
class RateLimitProperties {
    /** 是否启用限流，关闭时过滤器直接放行。 */
    @Volatile
    var enabled: Boolean = true

    /** 令牌桶容量，即允许的瞬时突发请求数。 */
    @Volatile
    var capacity: Long = 20

    /** 每个 [refillPeriod] 匀速补充的令牌数量。 */
    @Volatile
    var refillTokens: Long = 10

    /** 令牌补充周期，[refillTokens] 个令牌在该时长内线性补充。 */
    @Volatile
    var refillPeriod: Duration = Duration.ofSeconds(10)

    /** 单次请求需要消耗的令牌数。 */
    @Volatile
    var requestCost: Long = 1

    /** 单个 IP 的令牌桶在 Redis 中的存活时间（秒），到期清理以避免无界增长。 */
    @Volatile
    var bucketTtlSeconds: Long = 600

    /**
     * 是否信任 `X-Forwarded-For` / `X-Real-IP` 解析客户端真实 IP。
     *
     * 仅当部署在会覆写这两个头的可信反向代理之后才应开启，
     * 否则客户端可伪造请求头绕过按 IP 维度的限流。
     */
    @Volatile
    var trustForwardedHeaders: Boolean = false
}
