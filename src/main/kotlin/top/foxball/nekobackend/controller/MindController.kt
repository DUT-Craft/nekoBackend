package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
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
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder

/** 想法接口，提供保存、删除、更新和查询能力，均支持单个与批量操作。 */
@RestController
@RequestMapping("/api/project/minds")
class MindController(
    private val mindService: MindService,
    private val builder: ResponseBuilder,
) {

    /** 查询审核通过的想法总数。 */
    @GetMapping("/count/approved")
    fun countApproved(): ResponseEntity<Response> {
        val count = mindService.countApproved()

        data class Response(
            val count: Long,
        )

        val rs = Response(
            count = count,
        )

        return builder.ok().data(rs).build()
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
        )

        val rs = Response(
            id = mind.id,
            title = mind.title,
            nickName = mind.nickName,
            status = mind.status,
            content = mind.content,
            mcId = mind.mcId,
        )

        return builder.ok().data(rs).build()
    }

    /** 批量保存想法。 */
    @PostMapping("/batch")
    fun saveBatch(@RequestBody request: MindBatchSaveRequest): ResponseEntity<Response> {
        val minds = mindService.saveBatch(request.items)

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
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
        )

        val rs = Response(
            id = mind.id,
            title = mind.title,
            nickName = mind.nickName,
            status = mind.status,
            content = mind.content,
            mcId = mind.mcId,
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
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
            )
        }

        return builder.ok().data(rs).build()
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
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 查询想法列表，支持通过 ids 和 statuses 参数批量查询。 */
    @GetMapping
    fun list(
        @RequestParam(required = false) ids: List<Int>?,
        @RequestParam(required = false) title: String?,
        @RequestParam(required = false) nickName: String?,
        @RequestParam(required = false) status: MindStatus?,
        @RequestParam(required = false) statuses: List<MindStatus>?,
        @RequestParam(required = false) mcId: String?,
    ): ResponseEntity<Response> {
        val minds = mindService.query(
            MindQueryRequest(
                ids = ids,
                title = title,
                nickName = nickName,
                status = status,
                statuses = statuses,
                mcId = mcId,
            )
        )

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
            )
        }

        return builder.ok().data(rs).build()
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
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 更新单个想法。 */
    @PutMapping("/{id}")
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
        )

        val rs = Response(
            id = mind.id,
            title = mind.title,
            nickName = mind.nickName,
            status = mind.status,
            content = mind.content,
            mcId = mind.mcId,
        )

        return builder.ok().data(rs).build()
    }

    /** 批量更新想法。 */
    @PutMapping("/batch")
    fun updateBatch(@RequestBody request: MindBatchUpdateRequest): ResponseEntity<Response> {
        val minds = mindService.updateBatch(request.items)

        data class Response(
            val id: Int?,
            val title: String?,
            val nickName: String?,
            val status: MindStatus?,
            val content: String?,
            val mcId: String?,
        )

        val rs = minds.map {
            Response(
                id = it.id,
                title = it.title,
                nickName = it.nickName,
                status = it.status,
                content = it.content,
                mcId = it.mcId,
            )
        }

        return builder.ok().data(rs).build()
    }

    /** 删除单个想法。 */
    @DeleteMapping("/{id}")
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
}
