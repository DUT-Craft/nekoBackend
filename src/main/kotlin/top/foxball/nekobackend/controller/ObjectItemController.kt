package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.http.CacheControl
import org.springframework.web.bind.annotation.*
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdateStatus
import top.foxball.nekobackend.service.project.*
import top.foxball.nekobackend.security.permission.RequireRole
import top.foxball.nekobackend.security.SecurityContexts
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder
import java.time.LocalDateTime
import java.time.Duration

/** 项目条目接口，提供保存、批量保存、查询、批量查询、更新和批量更新能力。 */
@RestController
@RequestMapping("/api/project/object-items")
class ObjectItemController(
    private val objectItemService: ObjectItemService,
    private val objectItemUpdateService: ObjectItemUpdateService,
    private val objectItemCommentService: ObjectItemCommentService,
    private val joinApplicationService: JoinApplicationService,
    private val builder: ResponseBuilder,
) {

    /** 查询制作中的项目总数，data 直接返回非负整数。 */
    @GetMapping("/count/in-progress")
    fun countInProgress(): ResponseEntity<Response> {
        val count = objectItemService.countInProgress()
        return cachePublicResponse(builder.ok().data(count).build())
    }

    /** 保存单个项目条目。 */
    @PostMapping
    fun save(@RequestBody request: ObjectItemSaveRequest): ResponseEntity<Response> {
        val item = objectItemService.save(request)
        return builder.ok().data(item).build()
    }

    /** 批量保存项目条目。 */
    @PostMapping("/batch")
    @RequireRole("ADMIN")
    fun saveBatch(@RequestBody request: ObjectItemBatchSaveRequest): ResponseEntity<Response> {
        val items = objectItemService.saveBatch(request.items)
        return builder.ok().data(items).build()
    }

    /** 按 ID 查询单个项目条目。 */
    @GetMapping("/{id}")
    fun getById(@PathVariable id: Int): ResponseEntity<Response> {
        val item = objectItemService.findById(id)
        return builder.ok().data(item).build()
    }

    /** 按状态查询对应的项目条目。 */
    @GetMapping("/status/{status}")
    fun listByStatus(@PathVariable status: ObjectItemStatus): ResponseEntity<Response> {
        val items = objectItemService.findByStatus(status)
        return cachePublicResponse(builder.ok().data(items).build())
    }

    /** 查询项目条目列表，支持通过 ids 参数批量查询；传入 page/size 时返回分页结果。 */
    @GetMapping
    fun list(
        @RequestParam(required = false) ids: List<Int>?,
        @RequestParam(required = false) title: String?,
        @RequestParam(required = false) type: String?,
        @RequestParam(required = false) status: ObjectItemStatus?,
        @RequestParam(required = false) statuses: List<ObjectItemStatus>?,
        @RequestParam(required = false) leader: String?,
        @RequestParam(required = false) leaderMcId: String?,
        @RequestParam(required = false) tags: List<String>?,
        @RequestParam(required = false) page: Int?,
        @RequestParam(required = false) size: Int?,
        @RequestParam(required = false) sort: String?,
    ): ResponseEntity<Response> {
        val request = ObjectItemQueryRequest(
            ids = ids,
            title = title,
            type = type,
            status = status,
            statuses = statuses,
            leader = leader,
            leaderMcId = leaderMcId,
            tags = tags,
        )

        data class PageResponse(
            val content: List<ObjectItemResponse>,
            val totalElements: Long,
            val totalPages: Int,
            val page: Int,
            val size: Int,
        )

        val rs: Any = if (page != null || size != null) {
            val vo = objectItemService.queryPage(request, page ?: 0, size ?: DEFAULT_PAGE_SIZE, sort ?: DEFAULT_SORT)
            PageResponse(
                content = vo.content,
                totalElements = vo.totalElements,
                totalPages = vo.totalPages,
                page = vo.page,
                size = vo.size,
            )
        } else {
            objectItemService.query(request)
        }

        return cachePublicResponse(builder.ok().data(rs).build())
    }

    /** 使用请求体查询项目条目，适合批量 ID 和复杂条件查询。 */
    @PostMapping("/query")
    fun query(@RequestBody request: ObjectItemQueryRequest): ResponseEntity<Response> {
        val items = objectItemService.query(request)
        return builder.ok().data(items).build()
    }

    /** 更新单个项目条目。 */
    @PutMapping("/{id}")
    @RequireRole("ADMIN")
    fun update(
        @PathVariable id: Int,
        @RequestBody request: ObjectItemUpdateRequest,
    ): ResponseEntity<Response> {
        val item = objectItemService.update(id, request)
        return builder.ok().data(item).build()
    }

    /** 批量更新项目条目。 */
    @PutMapping("/batch")
    @RequireRole("ADMIN")
    fun updateBatch(@RequestBody request: ObjectItemBatchUpdateRequest): ResponseEntity<Response> {
        val items = objectItemService.updateBatch(request.items)
        return builder.ok().data(items).build()
    }

    /** 批量软删除项目条目（置为 DELETED）。 */
    @DeleteMapping("/batch")
    @RequireRole("ADMIN")
    fun deleteBatch(@RequestBody request: ObjectItemBatchDeleteRequest): ResponseEntity<Response> {
        objectItemService.deleteBatch(request.ids)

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

    /** 按项目 ID 查询项目动态列表。 */
    @GetMapping("/{id}/updates")
    fun listUpdates(
        @PathVariable id: Int,
        @RequestParam(required = false) status: ObjectItemUpdateStatus?,
    ): ResponseEntity<Response> {
        val updates = objectItemUpdateService.findByObjectItem(id, status)

        data class Response(
            val id: Int?,
            val objectItemId: Int?,
            val title: String?,
            val content: String?,
            val imageUrl: String?,
            val status: ObjectItemUpdateStatus?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        val rs = updates.map {
            Response(
                id = it.id,
                objectItemId = it.objectItemId,
                title = it.title,
                content = it.content,
                imageUrl = it.imageUrl,
                status = it.status,
                createTime = it.createTime,
                updateTime = it.updateTime,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 按项目 ID 查询项目评论列表。 */
    @GetMapping("/{id}/comments")
    fun listComments(
        @PathVariable id: Int,
        @RequestParam(required = false) status: ObjectItemCommentStatus?,
    ): ResponseEntity<Response> {
        val comments = objectItemCommentService.findByObjectItem(id, status)

        data class Response(
            val id: Int?,
            val objectItemId: Int?,
            val nickName: String?,
            val content: String?,
            val status: ObjectItemCommentStatus?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        val rs = comments.map {
            Response(
                id = it.id,
                objectItemId = it.objectItemId,
                nickName = it.nickName,
                content = it.content,
                status = it.status,
                createTime = it.createTime,
                updateTime = it.updateTime,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 公开发表一条项目评论。 */
    @PostMapping("/{id}/comments")
    fun createComment(
        @PathVariable id: Int,
        @RequestBody request: ObjectItemCommentSaveRequest,
    ): ResponseEntity<Response> {
        val comment = objectItemCommentService.create(id, request)

        data class Response(
            val id: Int?,
            val objectItemId: Int?,
            val nickName: String?,
            val content: String?,
            val status: ObjectItemCommentStatus?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
        )

        val rs = Response(
            id = comment.id,
            objectItemId = comment.objectItemId,
            nickName = comment.nickName,
            content = comment.content,
            status = comment.status,
            createTime = comment.createTime,
            updateTime = comment.updateTime,
        )

        return builder.ok().data(rs).build()
    }

    /** 按项目发起加入申请。 */
    @PostMapping("/{id}/join-applications")
    fun createJoinApplication(
        @PathVariable id: Int,
        @RequestBody request: JoinApplicationSaveRequest,
    ): ResponseEntity<Response> {
        val application = joinApplicationService.create(id, request)

        data class Response(
            val id: Int?,
            val objectItemId: Int?,
            val nickName: String?,
            val mcId: String?,
            val contact: String?,
            val reason: String?,
            val skill: String?,
            val status: JoinApplicationStatus?,
            val rejectReason: String?,
            val createTime: LocalDateTime?,
            val updateTime: LocalDateTime?,
            val trackingToken: String?,
        )

        val rs = Response(
            id = application.id,
            objectItemId = application.objectItemId,
            nickName = application.nickName,
            mcId = application.mcId,
            contact = application.contact,
            reason = application.reason,
            skill = application.skill,
            status = application.status,
            rejectReason = application.rejectReason,
            createTime = application.createTime,
            updateTime = application.updateTime,
            trackingToken = application.trackingToken,
        )

        return builder.ok().data(rs).build()
    }

    @GetMapping("/{id}/join-applications/{applicationId}/status")
    fun getTrackedJoinApplication(
        @PathVariable id: Int,
        @PathVariable applicationId: Int,
        @RequestHeader(name = "X-Submission-Tracking-Token", required = false) trackingToken: String?,
    ): ResponseEntity<Response> {
        return builder.ok()
            .data(joinApplicationService.findTracked(id, applicationId, trackingToken.orEmpty()))
            .build()
    }

    private companion object {
        const val DEFAULT_PAGE_SIZE = 20
        const val DEFAULT_SORT = "id,desc"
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
