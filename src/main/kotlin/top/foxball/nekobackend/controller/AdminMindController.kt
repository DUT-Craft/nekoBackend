package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import top.foxball.nekobackend.datasource.jdbc.project.MindStatus
import top.foxball.nekobackend.security.permission.RequireRole
import top.foxball.nekobackend.service.project.AdminBatchStatusRequest
import top.foxball.nekobackend.service.project.MindQueryRequest
import top.foxball.nekobackend.service.project.MindResponse
import top.foxball.nekobackend.service.project.MindService
import top.foxball.nekobackend.service.project.MindUpdateRequest
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder

/**
 * 全局管理员想法查询接口。
 *
 * 与 [/api/project/minds] 下的公开 / 项目方接口不同，本控制器面向全局管理员后台：
 * 通过 JWT 鉴权 + [RequireRole]("ADMIN") 校验，支持跨状态分页查询，
 * 便于管理员「全部」视图一次请求完成，无需按状态并行拉取再合并。
 *
 * 复用 [MindService.queryPage] 的分页能力；由于当前请求已通过管理员 JWT 认证，
 * [MindServiceImpl] 不会对管理员收口状态可见性，可返回全部状态（含 PENDING / REJECTED / DELETED）。
 */
@RestController
@RequestMapping("/api/admin/minds")
@RequireRole("ADMIN")
class AdminMindController(
    private val mindService: MindService,
    private val builder: ResponseBuilder,
) {

    /**
     * 分页查询全状态想法列表。
     *
     * [statuses] 留空时返回全部状态（含 PENDING / REJECTED / DELETED 等非公开状态）；
     * page 从 0 开始；sort 格式为 "属性,方向"（支持 id / createTime / updateTime，默认 createTime,desc）。
     */
    @GetMapping
    fun list(
        @RequestParam(required = false) statuses: List<MindStatus>?,
        @RequestParam(required = false) title: String?,
        @RequestParam(required = false) nickName: String?,
        @RequestParam(required = false) page: Int?,
        @RequestParam(required = false) size: Int?,
        @RequestParam(required = false) sort: String?,
    ): ResponseEntity<Response> {
        val request = MindQueryRequest(
            title = title,
            nickName = nickName,
            statuses = statuses,
        )
        val vo = mindService.queryPage(
            request,
            page ?: DEFAULT_PAGE,
            size ?: DEFAULT_PAGE_SIZE,
            sort ?: DEFAULT_SORT,
        )

        data class AdminMindPage(
            val list: List<MindResponse>,
            val total: Long,
            val page: Int,
            val size: Int,
        )

        val rs = AdminMindPage(
            list = vo.content,
            total = vo.totalElements,
            page = vo.page,
            size = vo.size,
        )
        return builder.ok().data(rs).build()
    }

    /**
     * 管理员批量修改想法状态。
     *
     * 与项目方批量更新区分：本接口走 JWT 鉴权，请求体仅含 { ids, status }，仅改状态。
     */
    @PutMapping("/batch/status")
    fun batchStatus(@RequestBody request: AdminBatchStatusRequest<MindStatus>): ResponseEntity<Response> {
        val updateRequests = request.ids.map {
            MindUpdateRequest(id = it, status = request.status)
        }
        mindService.updateBatch(updateRequests)

        data class Response(
            val updated: Boolean,
            val ids: List<Int>,
            val status: MindStatus,
        )

        val rs = Response(
            updated = true,
            ids = request.ids,
            status = request.status,
        )
        return builder.ok().data(rs).build()
    }

    private companion object {
        const val DEFAULT_PAGE = 0
        const val DEFAULT_PAGE_SIZE = 20
        const val DEFAULT_SORT = "createTime,desc"
    }
}
