package top.foxball.nekobackend.security.ratelimit

import com.alibaba.fastjson2.JSON
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import top.foxball.nekobackend.config.RateLimitProperties
import top.foxball.nekobackend.shared.Response
import java.nio.charset.StandardCharsets

/**
 * 基于 IP 的令牌桶限流过滤器。
 *
 * 接入在 JWT 认证之前，先消耗令牌再进入鉴权与业务，可在登录等公开接口上
 * 抵御暴力破解和刷量。命中限流时直接写出 429 响应并附带 `Retry-After` 头；
 * 正常放行的响应会带上 `X-RateLimit-*` 头，便于客户端感知额度。
 */
@Component
class RateLimitFilter(
    private val rateLimiter: TokenBucketRateLimiter,
    private val properties: RateLimitProperties,
) : OncePerRequestFilter() {

    private val log = LoggerFactory.getLogger(this.javaClass)

    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        filterChain: FilterChain,
    ) {
        if (!properties.enabled) {
            filterChain.doFilter(request, response)
            return
        }

        // CORS 预检请求不消耗令牌。
        if (HttpMethod.OPTIONS.matches(request.method)) {
            filterChain.doFilter(request, response)
            return
        }

        val clientIp = resolveClientIp(request)
        val result = rateLimiter.tryConsume(clientIp)

        response.setHeader("X-RateLimit-Limit", properties.capacity.toString())
        response.setHeader("X-RateLimit-Remaining", result.remaining.toInt().toString())

        if (result.allowed) {
            filterChain.doFilter(request, response)
        } else {
            if (result.retryAfterSeconds > 0) {
                response.setHeader(HttpHeaders.RETRY_AFTER, result.retryAfterSeconds.toString())
            }
            log.warn("Rate limit exceeded: ip={}, uri={}", clientIp, request.requestURI)
            writeTooManyRequests(response, result.retryAfterSeconds)
        }
    }

    /**
     * 解析真实客户端 IP。
     *
     * 默认仅信任 Servlet 容器的直连地址；仅在开启 [RateLimitProperties.trustForwardedHeaders]
     * 时才读取反向代理写入的 `X-Forwarded-For` / `X-Real-IP`，避免客户端伪造头绕过限流。
     */
    private fun resolveClientIp(request: HttpServletRequest): String {
        if (properties.trustForwardedHeaders) {
            val forwarded = request.getHeader("X-Forwarded-For")
            if (!forwarded.isNullOrBlank()) {
                return forwarded.substringBefore(',').trim()
            }
            val realIp = request.getHeader("X-Real-IP")
            if (!realIp.isNullOrBlank()) {
                return realIp.trim()
            }
        }
        return request.remoteAddr ?: "unknown"
    }

    /** 统一输出与 [top.foxball.nekobackend.shared.ResponseBuilder] 一致格式的 429 响应。 */
    private fun writeTooManyRequests(response: HttpServletResponse, retryAfter: Long) {
        val status = HttpStatus.TOO_MANY_REQUESTS.value()
        response.status = status
        response.contentType = MediaType.APPLICATION_JSON_VALUE
        response.characterEncoding = StandardCharsets.UTF_8.name()
        response.writer.write(
            JSON.toJSONString(
                Response(
                    status = status,
                    message = if (retryAfter > 0) "请求过于频繁，请 ${retryAfter}s 后重试" else "请求过于频繁",
                    data = emptyMap<String, Any>(),
                )
            )
        )
    }
}
