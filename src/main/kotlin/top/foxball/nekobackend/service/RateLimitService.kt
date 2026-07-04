package top.foxball.nekobackend.service

import org.springframework.boot.convert.DurationStyle
import org.springframework.stereotype.Service
import top.foxball.nekobackend.config.RateLimitProperties
import top.foxball.nekobackend.handlder.ParamErrorException
import java.time.Duration

/**
 * 限流配置当前快照，管理员接口读取用。
 *
 * [refillPeriod] 以 ISO-8601 形式输出（如 `PT10S`）。
 */
data class RateLimitConfigView(
    val enabled: Boolean,
    val capacity: Long,
    val refillTokens: Long,
    val refillPeriod: String,
    val requestCost: Long,
    val bucketTtlSeconds: Long,
    val trustForwardedHeaders: Boolean,
)

/**
 * 限流参数动态更新请求，所有字段可选，仅传入的字段会被覆盖。
 *
 * [refillPeriod] 接受 `10s`、`5m` 等简单格式，或 `PT10S` 等 ISO-8601 格式。
 */
data class RateLimitUpdateRequest(
    val enabled: Boolean? = null,
    val capacity: Long? = null,
    val refillTokens: Long? = null,
    val refillPeriod: String? = null,
    val requestCost: Long? = null,
    val bucketTtlSeconds: Long? = null,
    val trustForwardedHeaders: Boolean? = null,
)

/**
 * 限流配置管理服务。
 *
 * 直接在内存中改写 [RateLimitProperties] 单例字段，由于过滤器每次请求都实时读取，
 * 修改对后续请求立即生效、无需重启。注意：运行期改动不落盘，重启后会回到 .env 中的基线值。
 */
@Service
class RateLimitService(
    private val properties: RateLimitProperties,
) {
    /** 返回当前生效的限流配置快照。 */
    fun snapshot(): RateLimitConfigView = RateLimitConfigView(
        enabled = properties.enabled,
        capacity = properties.capacity,
        refillTokens = properties.refillTokens,
        refillPeriod = properties.refillPeriod.toString(),
        requestCost = properties.requestCost,
        bucketTtlSeconds = properties.bucketTtlSeconds,
        trustForwardedHeaders = properties.trustForwardedHeaders,
    )

    /**
     * 校验并应用部分更新。先校验全部入参、计算最终值，最后一次性写回，
     * 保证任一字段非法时整体配置不被破坏。
     */
    fun update(request: RateLimitUpdateRequest): RateLimitConfigView {
        val newCapacity = request.capacity
        if (newCapacity != null && newCapacity < 1L) {
            throw ParamErrorException("capacity 必须 >= 1")
        }
        val newRefillTokens = request.refillTokens
        if (newRefillTokens != null && newRefillTokens < 0L) {
            throw ParamErrorException("refillTokens 不能为负")
        }
        val newRefillPeriod = request.refillPeriod?.let { parseDuration(it) }
        if (newRefillPeriod != null && newRefillPeriod.toMillis() < 1L) {
            throw ParamErrorException("refillPeriod 必须 >= 1ms")
        }
        val newRequestCost = request.requestCost
        if (newRequestCost != null && newRequestCost < 1L) {
            throw ParamErrorException("requestCost 必须 >= 1")
        }
        val newBucketTtl = request.bucketTtlSeconds
        if (newBucketTtl != null && newBucketTtl < 1L) {
            throw ParamErrorException("bucketTtlSeconds 必须 >= 1")
        }

        // 单次请求消耗不能超过桶容量，否则令牌永远凑不齐、所有请求都会被拒。
        val effectiveCapacity = newCapacity ?: properties.capacity
        val effectiveRequestCost = newRequestCost ?: properties.requestCost
        if (effectiveRequestCost > effectiveCapacity) {
            throw ParamErrorException("requestCost($effectiveRequestCost) 不能大于 capacity($effectiveCapacity)")
        }

        newCapacity?.let { properties.capacity = it }
        newRefillTokens?.let { properties.refillTokens = it }
        newRefillPeriod?.let { properties.refillPeriod = it }
        newRequestCost?.let { properties.requestCost = it }
        newBucketTtl?.let { properties.bucketTtlSeconds = it }
        request.enabled?.let { properties.enabled = it }
        request.trustForwardedHeaders?.let { properties.trustForwardedHeaders = it }

        return snapshot()
    }

    /** 解析 `10s` / `PT10S` 两种形式的时长，非法时抛 400。 */
    private fun parseDuration(text: String): Duration {
        return try {
            DurationStyle.detect(text).parse(text)
        } catch (ex: Exception) {
            throw ParamErrorException("refillPeriod 格式无效，支持 '10s' 或 'PT10S' 形式")
        }
    }
}
