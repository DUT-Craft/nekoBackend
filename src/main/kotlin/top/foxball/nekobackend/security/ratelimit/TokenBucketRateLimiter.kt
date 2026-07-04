package top.foxball.nekobackend.security.ratelimit

import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.data.redis.core.script.DefaultRedisScript
import org.springframework.stereotype.Component
import top.foxball.nekobackend.config.RateLimitProperties

/**
 * 一次限流判定的结果。
 *
 * @param allowed 是否放行当前请求
 * @param remaining 放行/拒绝后桶内剩余的令牌数（拒绝时为不足扣减后的值）
 * @param retryAfterSeconds 被拒绝时建议的最短重试等待秒数，放行时为 0
 */
data class RateLimitResult(
    val allowed: Boolean,
    val remaining: Double,
    val retryAfterSeconds: Long,
)

/**
 * 基于 Redis + Lua 脚本的令牌桶限流器。
 *
 * 令牌的补充与扣减在 Lua 脚本中一次完成，借助 Redis 单线程模型保证原子性，
 * 避免并发请求竞态导致的超发。每个客户端 IP 对应一个独立的桶（Redis Hash），
 * 配置参数每次调用都从 [RateLimitProperties] 实时读取，因而限流策略可动态调整。
 */
@Component
class TokenBucketRateLimiter(
    private val redisTemplate: StringRedisTemplate,
    private val properties: RateLimitProperties,
) {
    private val log = LoggerFactory.getLogger(this.javaClass)

    companion object {
        private const val KEY_PREFIX = "neko:ratelimit:ip:"
    }

    private val script = DefaultRedisScript<String>().apply {
        setScriptText(
            """
            local key = KEYS[1]
            local capacity = tonumber(ARGV[1])
            local refillTokens = tonumber(ARGV[2])
            local refillPeriodMillis = tonumber(ARGV[3])
            local cost = tonumber(ARGV[4])
            local now = tonumber(ARGV[5])
            local ttlSeconds = tonumber(ARGV[6])

            local values = redis.call('HMGET', key, 'tokens', 'ts')
            local tokens = tonumber(values[1])
            local ts = tonumber(values[2])

            if tokens == nil then
                tokens = capacity
                ts = now
            else
                local elapsed = now - ts
                if elapsed > 0 and refillPeriodMillis > 0 then
                    tokens = tokens + elapsed * refillTokens / refillPeriodMillis
                    if tokens > capacity then
                        tokens = capacity
                    end
                    ts = now
                end
            end

            local allowed = 0
            if tokens >= cost then
                tokens = tokens - cost
                allowed = 1
            end

            redis.call('HSET', key, 'tokens', tostring(tokens), 'ts', tostring(ts))
            redis.call('EXPIRE', key, ttlSeconds)

            local retryAfter = 0
            if allowed == 0 and refillTokens > 0 then
                local deficit = cost - tokens
                if deficit > 0 then
                    retryAfter = math.ceil(deficit * refillPeriodMillis / refillTokens / 1000.0)
                    if retryAfter < 1 then
                        retryAfter = 1
                    end
                end
            end

            return tostring(allowed) .. '|' .. tostring(tokens) .. '|' .. tostring(retryAfter)
            """.trimIndent()
        )
        resultType = String::class.java
    }

    /**
     * 尝试为指定客户端标识消耗 [RateLimitProperties.requestCost] 个令牌。
     *
     * @param bucketKey 客户端标识（通常是客户端 IP）
     * @return 限流判定结果；Redis 异常时 fail-open 放行，避免限流组件故障影响主流程
     */
    fun tryConsume(bucketKey: String): RateLimitResult {
        if (!properties.enabled) {
            return RateLimitResult(true, properties.capacity.toDouble(), 0)
        }

        val now = System.currentTimeMillis()
        val raw = try {
            redisTemplate.execute(
                script,
                listOf(KEY_PREFIX + bucketKey),
                properties.capacity.toString(),
                properties.refillTokens.toString(),
                properties.refillPeriod.toMillis().toString(),
                properties.requestCost.toString(),
                now.toString(),
                properties.bucketTtlSeconds.toString(),
            )
        } catch (ex: Exception) {
            log.warn("Rate limiter Redis error, failing open for bucketKey={}", bucketKey, ex)
            return RateLimitResult(true, properties.capacity.toDouble(), 0)
        }

        if (raw.isNullOrBlank()) {
            return RateLimitResult(true, properties.capacity.toDouble(), 0)
        }

        val parts = raw.split('|')
        val allowed = parts.getOrNull(0) == "1"
        val remaining = parts.getOrNull(1)?.toDoubleOrNull() ?: properties.capacity.toDouble()
        val retryAfter = parts.getOrNull(2)?.toLongOrNull() ?: 0
        return RateLimitResult(allowed, remaining, retryAfter)
    }
}
