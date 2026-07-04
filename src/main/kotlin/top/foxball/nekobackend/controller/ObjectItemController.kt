package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus
import top.foxball.nekobackend.service.project.*
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder

/** 项目条目接口，提供保存、批量保存、查询、批量查询、更新和批量更新能力。 */
@RestController
@RequestMapping("/api/project/object-items")
class ObjectItemController(
    private val objectItemService: ObjectItemService,
    private val builder: ResponseBuilder,
) {

    /** 查询制作中的项目总数。 */
    @GetMapping("/count/in-progress")
    fun countInProgress(): ResponseEntity<Response> {
        val count = objectItemService.countInProgress()

        data class Response(
            val count: Long,
        )

        val rs = Response(
            count = count,
        )

        return builder.ok().data(rs).build()
    }

    /** 保存单个项目条目。 */
    @PostMapping
    fun save(@RequestBody request: ObjectItemSaveRequest): ResponseEntity<Response> {
        val item = objectItemService.save(request)

        data class Response(
            val id: Int?,
            val title: String?,
            val type: String?,
            val introduction: String?,
            val description: String?,
            val status: ObjectItemStatus?,
            val leader: String?,
            val needMembers: List<NeedMemberItemResponse>,
            val tags: List<String>,
            val leaderMcId: String?,
            val contactInformation: String?,
            val hasControlPassword: Boolean,
        )

        val rs = Response(
            id = item.id,
            title = item.title,
            type = item.type,
            introduction = item.introduction,
            description = item.description,
            status = item.status,
            leader = item.leader,
            needMembers = item.needMembers,
            tags = item.tags,
            leaderMcId = item.leaderMcId,
            contactInformation = item.contactInformation,
            hasControlPassword = item.hasControlPassword,
        )

        return builder.ok().data(rs).build()
    }

    /** 批量保存项目条目。 */
    @PostMapping("/batch")
    fun saveBatch(@RequestBody request: ObjectItemBatchSaveRequest): ResponseEntity<Response> {
        val items = objectItemService.saveBatch(request.items)

        data class Response(
            val id: Int?,
            val title: String?,
            val type: String?,
            val introduction: String?,
            val description: String?,
            val status: ObjectItemStatus?,
            val leader: String?,
            val needMembers: List<NeedMemberItemResponse>,
            val tags: List<String>,
            val leaderMcId: String?,
            val contactInformation: String?,
            val hasControlPassword: Boolean,
        )

        val rs = items.map {
            Response(
                id = it.id,
                title = it.title,
                type = it.type,
                introduction = it.introduction,
                description = it.description,
                status = it.status,
                leader = it.leader,
                needMembers = it.needMembers,
                tags = it.tags,
                leaderMcId = it.leaderMcId,
                contactInformation = it.contactInformation,
                hasControlPassword = it.hasControlPassword,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 按 ID 查询单个项目条目。 */
    @GetMapping("/{id}")
    fun getById(@PathVariable id: Int): ResponseEntity<Response> {
        val item = objectItemService.findById(id)

        data class Response(
            val id: Int?,
            val title: String?,
            val type: String?,
            val introduction: String?,
            val description: String?,
            val status: ObjectItemStatus?,
            val leader: String?,
            val needMembers: List<NeedMemberItemResponse>,
            val tags: List<String>,
            val leaderMcId: String?,
            val contactInformation: String?,
            val hasControlPassword: Boolean,
        )

        val rs = Response(
            id = item.id,
            title = item.title,
            type = item.type,
            introduction = item.introduction,
            description = item.description,
            status = item.status,
            leader = item.leader,
            needMembers = item.needMembers,
            tags = item.tags,
            leaderMcId = item.leaderMcId,
            contactInformation = item.contactInformation,
            hasControlPassword = item.hasControlPassword,
        )

        return builder.ok().data(rs).build()
    }

    /** 按状态查询对应的项目条目。 */
    @GetMapping("/status/{status}")
    fun listByStatus(@PathVariable status: ObjectItemStatus): ResponseEntity<Response> {
        val items = objectItemService.findByStatus(status)

        data class Response(
            val id: Int?,
            val title: String?,
            val type: String?,
            val introduction: String?,
            val description: String?,
            val status: ObjectItemStatus?,
            val leader: String?,
            val needMembers: List<NeedMemberItemResponse>,
            val tags: List<String>,
            val leaderMcId: String?,
            val contactInformation: String?,
            val hasControlPassword: Boolean,
        )

        val rs = items.map {
            Response(
                id = it.id,
                title = it.title,
                type = it.type,
                introduction = it.introduction,
                description = it.description,
                status = it.status,
                leader = it.leader,
                needMembers = it.needMembers,
                tags = it.tags,
                leaderMcId = it.leaderMcId,
                contactInformation = it.contactInformation,
                hasControlPassword = it.hasControlPassword,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 查询项目条目列表，支持通过 ids 参数批量查询。 */
    @GetMapping
    fun list(
        @RequestParam(required = false) ids: List<Int>?,
        @RequestParam(required = false) title: String?,
        @RequestParam(required = false) type: String?,
        @RequestParam(required = false) status: ObjectItemStatus?,
        @RequestParam(required = false) leader: String?,
        @RequestParam(required = false) leaderMcId: String?,
        @RequestParam(required = false) tags: List<String>?,
    ): ResponseEntity<Response> {
        val items = objectItemService.query(
            ObjectItemQueryRequest(
                ids = ids,
                title = title,
                type = type,
                status = status,
                leader = leader,
                leaderMcId = leaderMcId,
                tags = tags,
            )
        )

        data class Response(
            val id: Int?,
            val title: String?,
            val type: String?,
            val introduction: String?,
            val description: String?,
            val status: ObjectItemStatus?,
            val leader: String?,
            val needMembers: List<NeedMemberItemResponse>,
            val tags: List<String>,
            val leaderMcId: String?,
            val contactInformation: String?,
            val hasControlPassword: Boolean,
        )

        val rs = items.map {
            Response(
                id = it.id,
                title = it.title,
                type = it.type,
                introduction = it.introduction,
                description = it.description,
                status = it.status,
                leader = it.leader,
                needMembers = it.needMembers,
                tags = it.tags,
                leaderMcId = it.leaderMcId,
                contactInformation = it.contactInformation,
                hasControlPassword = it.hasControlPassword,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 使用请求体查询项目条目，适合批量 ID 和复杂条件查询。 */
    @PostMapping("/query")
    fun query(@RequestBody request: ObjectItemQueryRequest): ResponseEntity<Response> {
        val items = objectItemService.query(request)

        data class Response(
            val id: Int?,
            val title: String?,
            val type: String?,
            val introduction: String?,
            val description: String?,
            val status: ObjectItemStatus?,
            val leader: String?,
            val needMembers: List<NeedMemberItemResponse>,
            val tags: List<String>,
            val leaderMcId: String?,
            val contactInformation: String?,
            val hasControlPassword: Boolean,
        )

        val rs = items.map {
            Response(
                id = it.id,
                title = it.title,
                type = it.type,
                introduction = it.introduction,
                description = it.description,
                status = it.status,
                leader = it.leader,
                needMembers = it.needMembers,
                tags = it.tags,
                leaderMcId = it.leaderMcId,
                contactInformation = it.contactInformation,
                hasControlPassword = it.hasControlPassword,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 更新单个项目条目。 */
    @PutMapping("/{id}")
    fun update(
        @PathVariable id: Int,
        @RequestBody request: ObjectItemUpdateRequest,
    ): ResponseEntity<Response> {
        val item = objectItemService.update(id, request)

        data class Response(
            val id: Int?,
            val title: String?,
            val type: String?,
            val introduction: String?,
            val description: String?,
            val status: ObjectItemStatus?,
            val leader: String?,
            val needMembers: List<NeedMemberItemResponse>,
            val tags: List<String>,
            val leaderMcId: String?,
            val contactInformation: String?,
            val hasControlPassword: Boolean,
        )

        val rs = Response(
            id = item.id,
            title = item.title,
            type = item.type,
            introduction = item.introduction,
            description = item.description,
            status = item.status,
            leader = item.leader,
            needMembers = item.needMembers,
            tags = item.tags,
            leaderMcId = item.leaderMcId,
            contactInformation = item.contactInformation,
            hasControlPassword = item.hasControlPassword,
        )

        return builder.ok().data(rs).build()
    }

    /** 批量更新项目条目。 */
    @PutMapping("/batch")
    fun updateBatch(@RequestBody request: ObjectItemBatchUpdateRequest): ResponseEntity<Response> {
        val items = objectItemService.updateBatch(request.items)

        data class Response(
            val id: Int?,
            val title: String?,
            val type: String?,
            val introduction: String?,
            val description: String?,
            val status: ObjectItemStatus?,
            val leader: String?,
            val needMembers: List<NeedMemberItemResponse>,
            val tags: List<String>,
            val leaderMcId: String?,
            val contactInformation: String?,
            val hasControlPassword: Boolean,
        )

        val rs = items.map {
            Response(
                id = it.id,
                title = it.title,
                type = it.type,
                introduction = it.introduction,
                description = it.description,
                status = it.status,
                leader = it.leader,
                needMembers = it.needMembers,
                tags = it.tags,
                leaderMcId = it.leaderMcId,
                contactInformation = it.contactInformation,
                hasControlPassword = it.hasControlPassword,
            )
        }

        return builder.ok().data(rs).build()
    }
}
