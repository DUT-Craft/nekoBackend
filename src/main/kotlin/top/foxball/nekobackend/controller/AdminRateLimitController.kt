package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import top.foxball.nekobackend.security.permission.RequireRole
import top.foxball.nekobackend.service.RateLimitService
import top.foxball.nekobackend.service.RateLimitUpdateRequest
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder

/**
 * 管理端限流配置接口，支持查看当前生效值与运行期动态调整令牌桶参数。
 *
 * 调整立即对后续请求生效、无需重启；但改动仅在内存中，重启后回到 .env 基线值。
 */
@RestController
@RequestMapping("/api/admin/rate-limit")
@RequireRole("ADMIN")
class AdminRateLimitController(
    private val rateLimitService: RateLimitService,
    private val builder: ResponseBuilder,
) {
    /** 查询当前生效的限流配置。 */
    @GetMapping
    fun current(): ResponseEntity<Response> =
        builder.ok().data(rateLimitService.snapshot()).build()

    /** 按字段部分更新限流参数，返回更新后的完整配置。 */
    @PutMapping
    fun update(@RequestBody request: RateLimitUpdateRequest): ResponseEntity<Response> =
        builder.ok().data(rateLimitService.update(request)).build()
}
