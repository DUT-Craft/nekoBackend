package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus
import top.foxball.nekobackend.security.permission.RequireRole
import top.foxball.nekobackend.service.FileStorageService
import top.foxball.nekobackend.service.project.AdminBatchStatusRequest
import top.foxball.nekobackend.service.project.JoinApplicationManagementService
import top.foxball.nekobackend.service.project.ObjectItemQueryRequest
import top.foxball.nekobackend.service.project.ObjectItemResponse
import top.foxball.nekobackend.service.project.ObjectItemService
import top.foxball.nekobackend.service.project.ObjectItemUpdateRequest
import top.foxball.nekobackend.service.project.ProjectImagePolicy
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder

/**
 * 全局管理员项目条目查询接口。
 *
 * 与 [/api/admin/project/object-items] 下的项目方管理接口（基于 controlPassword）不同，
 * 本控制器面向全局管理员后台：通过 JWT 鉴权 + [RequireRole]("ADMIN") 校验，
 * 支持跨状态分页查询，便于管理员「全部」视图一次请求完成，无需按状态并行拉取再合并。
 */
@RestController
@RequestMapping("/api/admin/object-items")
@RequireRole("ADMIN")
class AdminObjectItemController(
    private val objectItemService: ObjectItemService,
    private val joinApplicationManagementService: JoinApplicationManagementService,
    private val fileStorageService: FileStorageService,
    private val builder: ResponseBuilder,
) {

    /**
     * 管理员根据 ID 获取单个项目全量信息（含非公开状态）。
     */
    @GetMapping("/{id}")
    fun getById(@PathVariable id: Int): ResponseEntity<Response> {
        val item = objectItemService.findById(id)
        return builder.ok().data(item).build()
    }

    /**
     * 管理员直接上传项目图片，走 JWT 鉴权。
     */
    @PostMapping("/{id}/images", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun uploadImage(
        @PathVariable id: Int,
        @RequestParam("file") file: MultipartFile,
    ): ResponseEntity<Response> {
        ProjectImagePolicy.validate(file)
        return builder.ok().data(fileStorageService.upload(null, file)).build()
    }

    /**
     * 分页查询全状态项目列表。
     *
     * [statuses] 留空时返回全部状态（含 PENDING / REJECTED / DELETED 等非公开状态）；
     * page 从 0 开始；sort 格式为 "属性,方向"（目前仅支持 id,desc）。
     */
    @GetMapping
    fun list(
        @RequestParam(required = false) statuses: List<ObjectItemStatus>?,
        @RequestParam(required = false) title: String?,
        @RequestParam(required = false) leader: String?,
        @RequestParam(required = false) page: Int?,
        @RequestParam(required = false) size: Int?,
        @RequestParam(required = false) sort: String?,
    ): ResponseEntity<Response> {
        val request = ObjectItemQueryRequest(
            title = title,
            leader = leader,
            statuses = statuses,
        )
        val vo = objectItemService.queryPage(
            request,
            page ?: DEFAULT_PAGE,
            size ?: DEFAULT_PAGE_SIZE,
            sort ?: DEFAULT_SORT,
        )

        data class AdminObjectItemPage(
            val list: List<ObjectItemResponse>,
            val total: Long,
            val page: Int,
            val size: Int,
        )

        val rs = AdminObjectItemPage(
            list = vo.content,
            total = vo.totalElements,
            page = vo.page,
            size = vo.size,
        )
        return builder.ok().data(rs).build()
    }

    /**
     * 管理员批量修改项目状态。
     *
     * 与项目方批量更新（PUT /api/project/object-items/batch，需 controlPassword）区分：
     * 本接口走 JWT 鉴权，请求体仅含 { ids, status }，仅改状态不改其他字段。
     */
    @PutMapping("/batch/status")
    fun batchStatus(@RequestBody request: AdminBatchStatusRequest<ObjectItemStatus>): ResponseEntity<Response> {
        val updateRequests = request.ids.map {
            ObjectItemUpdateRequest(id = it, status = request.status)
        }
        objectItemService.updateBatch(updateRequests)

        data class Response(
            val updated: Boolean,
            val ids: List<Int>,
            val status: ObjectItemStatus,
        )

        val rs = Response(
            updated = true,
            ids = request.ids,
            status = request.status,
        )
        return builder.ok().data(rs).build()
    }

    @GetMapping("/{id}/join-applications")
    fun listJoinApplications(
        @PathVariable id: Int,
        @RequestParam(required = false) status: JoinApplicationStatus?,
    ): ResponseEntity<Response> {
        return builder.ok()
            .data(joinApplicationManagementService.listByAdmin(id, status))
            .build()
    }

    @PostMapping("/{id}/join-applications/{applicationId}/accept")
    fun acceptJoinApplication(
        @PathVariable id: Int,
        @PathVariable applicationId: Int,
    ): ResponseEntity<Response> {
        return builder.ok()
            .data(joinApplicationManagementService.acceptByAdmin(id, applicationId))
            .build()
    }

    @PostMapping("/{id}/join-applications/{applicationId}/reject")
    fun rejectJoinApplication(
        @PathVariable id: Int,
        @PathVariable applicationId: Int,
        @RequestBody request: AdminJoinApplicationRejectRequest,
    ): ResponseEntity<Response> {
        return builder.ok()
            .data(joinApplicationManagementService.rejectByAdmin(id, applicationId, request.rejectReason))
            .build()
    }

    data class AdminJoinApplicationRejectRequest(
        val rejectReason: String? = null,
    )

    private companion object {
        const val DEFAULT_PAGE = 0
        const val DEFAULT_PAGE_SIZE = 20
        const val DEFAULT_SORT = "id,desc"
    }
}
