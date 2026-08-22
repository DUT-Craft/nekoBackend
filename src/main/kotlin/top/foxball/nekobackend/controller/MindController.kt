package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.http.CacheControl
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestHeader
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import top.foxball.nekobackend.datasource.jdbc.project.MindStatus
import top.foxball.nekobackend.service.project.MindBatchDeleteRequest
import top.foxball.nekobackend.service.project.MindBatchSaveRequest
import top.foxball.nekobackend.service.project.MindBatchUpdateRequest
import top.foxball.nekobackend.service.project.MindQueryRequest
import top.foxball.nekobackend.service.project.MindSaveRequest
import top.foxball.nekobackend.service.project.MindService
import top.foxball.nekobackend.service.project.MindUpdateRequest
import top.foxball.nekobackend.security.permission.RequireRole
import top.foxball.nekobackend.security.SecurityContexts
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder
import java.time.LocalDateTime
import java.time.Duration

/** 想法接口，提供保存、删除、更新和查询能力，均支持单个与批量操作。 */
@RestController
@RequestMapping("/api/project/minds")
class MindController(
    private val mindService: MindService,
    private val builder: ResponseBuilder,
) {

    /** 查询审核通过的想法总数，data 直接返回非负整数。 */
    @GetMapping("/count/approved")
    fun countApproved(): ResponseEntity<Response> {
        val count = mindService.countApproved()
        return cachePublicResponse(builder.ok().data(count).build())
    }

    /** 保存单个想法。 */
    @PostMapping
    fun save(@RequestBody request: MindSaveRequest): ResponseEntity<Response> {
        val mind = mindService.save(request)

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
            val trackingToken: String?,
        )

        val rs = Response(
            id = mind.id,
            title = mind.title,
            nickName = mind.nickName,
            status = mind.status,
            content = mind.content,
            mcId = mind.mcId,
            createTime = mind.createTime,
            updateTime = mind.updateTime,
            trackingToken = mind.trackingToken,
        )

        return builder.ok().data(rs).build()
    }

    @GetMapping("/{id}/status")
    fun getTrackedStatus(
        @PathVariable id: Int,
        @RequestHeader(name = "X-Submission-Tracking-Token", required = false) trackingToken: String?,
    ): ResponseEntity<Response> {
        val mind = mindService.findTracked(id, trackingToken.orEmpty())
        return builder.ok().data(mind).build()
    }

    /** 批量保存想法。 */
    @PostMapping("/batch")
    @RequireRole("ADMIN")
    fun saveBatch(@RequestBody request: MindBatchSaveRequest): ResponseEntity<Response> {
        val minds = mindService.saveBatch(request.items)

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
                createTime = it.createTime,
                updateTime = it.updateTime,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 按 ID 查询单个想法。 */
    @GetMapping("/{id}")
    fun getById(@PathVariable id: Int): ResponseEntity<Response> {
        val mind = mindService.findById(id)

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        val rs = Response(
            id = mind.id,
            title = mind.title,
            nickName = mind.nickName,
            status = mind.status,
            content = mind.content,
            mcId = mind.mcId,
            createTime = mind.createTime,
            updateTime = mind.updateTime,
        )

        return builder.ok().data(rs).build()
    }

    /** 按单个状态查询对应的想法。 */
    @GetMapping("/status/{status}")
    fun listByStatus(@PathVariable status: MindStatus): ResponseEntity<Response> {
        val minds = mindService.findByStatus(status)

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
                createTime = it.createTime,
                updateTime = it.updateTime,
            )
        }

        return cachePublicResponse(builder.ok().data(rs).build())
    }

    /** 按多个状态批量查询对应的想法。 */
    @GetMapping("/statuses")
    fun listByStatuses(@RequestParam statuses: List<MindStatus>): ResponseEntity<Response> {
        val minds = mindService.findByStatuses(statuses)

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
                createTime = it.createTime,
                updateTime = it.updateTime,
            )
        }

        return cachePublicResponse(builder.ok().data(rs).build())
    }

    /** 查询想法列表，支持分页与排序；未传 page/size 时返回全量。 */
    @GetMapping
    fun list(
        @RequestParam(required = false) ids: List<Int>?,
        @RequestParam(required = false) title: String?,
        @RequestParam(required = false) nickName: String?,
        @RequestParam(required = false) status: MindStatus?,
        @RequestParam(required = false) statuses: List<MindStatus>?,
        @RequestParam(required = false) mcId: String?,
        @RequestParam(required = false) page: Int?,
        @RequestParam(required = false) size: Int?,
        @RequestParam(required = false) sort: String?,
    ): ResponseEntity<Response> {
        val request = MindQueryRequest(
            ids = ids,
            title = title,
            nickName = nickName,
            status = status,
            statuses = statuses,
            mcId = mcId,
        )

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        data class PageResponse(
            val content: List<Response>,
            val totalElements: Long,
            val totalPages: Int,
            val page: Int,
            val size: Int,
        )

        val rs: Any = if (page != null || size != null) {
            val vo = mindService.queryPage(request, page ?: 0, size ?: DEFAULT_PAGE_SIZE, sort ?: DEFAULT_SORT)
            PageResponse(
                content = vo.content.map {
                    Response(
                        id = it.id,
                        title = it.title,
                        nickName = it.nickName,
                        status = it.status,
                        content = it.content,
                        mcId = it.mcId,
                        createTime = it.createTime,
                        updateTime = it.updateTime,
                    )
                },
                totalElements = vo.totalElements,
                totalPages = vo.totalPages,
                page = vo.page,
                size = vo.size,
            )
        } else {
            mindService.query(request).map {
                Response(
                    id = it.id,
                    title = it.title,
                    nickName = it.nickName,
                    status = it.status,
                    content = it.content,
                    mcId = it.mcId,
                    createTime = it.createTime,
                    updateTime = it.updateTime,
                )
            }
        }

        return cachePublicResponse(builder.ok().data(rs).build())
    }

    /** 使用请求体查询想法，适合批量 ID、多状态和复杂条件查询。 */
    @PostMapping("/query")
    fun query(@RequestBody request: MindQueryRequest): ResponseEntity<Response> {
        val minds = mindService.query(request)

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
                createTime = it.createTime,
                updateTime = it.updateTime,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 更新单个想法。 */
    @PutMapping("/{id}")
    @RequireRole("ADMIN")
    fun update(
        @PathVariable id: Int,
        @RequestBody request: MindUpdateRequest,
    ): ResponseEntity<Response> {
        val mind = mindService.update(id, request)

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        val rs = Response(
            id = mind.id,
            title = mind.title,
            nickName = mind.nickName,
            status = mind.status,
            content = mind.content,
            mcId = mind.mcId,
            createTime = mind.createTime,
            updateTime = mind.updateTime,
        )

        return builder.ok().data(rs).build()
    }

    /** 批量更新想法。 */
    @PutMapping("/batch")
    @RequireRole("ADMIN")
    fun updateBatch(@RequestBody request: MindBatchUpdateRequest): ResponseEntity<Response> {
        val minds = mindService.updateBatch(request.items)

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
                createTime = it.createTime,
                updateTime = it.updateTime,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 删除单个想法。 */
    @DeleteMapping("/{id}")
    @RequireRole("ADMIN")
    fun delete(@PathVariable id: Int): ResponseEntity<Response> {
        mindService.delete(id)

        data class Response(
            val deleted: Boolean,
            val id: Int,
        )

        val rs = Response(
            deleted = true,
            id = id,
        )

        return builder.ok().data(rs).build()
    }

    /** 批量删除想法。 */
    @DeleteMapping("/batch")
    @RequireRole("ADMIN")
    fun deleteBatch(@RequestBody request: MindBatchDeleteRequest): ResponseEntity<Response> {
        mindService.deleteBatch(request.ids)

        data class Response(
            val deleted: Boolean,
            val ids: List<Int>,
        )

        val rs = Response(
            deleted = true,
            ids = request.ids,
        )

        return builder.ok().data(rs).build()
    }

    private companion object {
        const val DEFAULT_PAGE_SIZE = 20
        const val DEFAULT_SORT = "createTime,desc"
        // 同一 URL 的响应内容随角色变化（匿名只见公开状态，管理员见全部），
        // 用 private 只允许浏览器缓存，禁止共享缓存/CDN 存储角色变体导致未审核内容泄露。
        val PUBLIC_CACHE_CONTROL: CacheControl = CacheControl.maxAge(Duration.ofSeconds(30)).cachePrivate()
    }

    private fun cachePublicResponse(response: ResponseEntity<Response>): ResponseEntity<Response> {
        if (SecurityContexts.isAdmin()) return response
        return ResponseEntity.status(response.statusCode)
            .headers(response.headers)
            .cacheControl(PUBLIC_CACHE_CONTROL)
            .body(response.body)
    }
}
