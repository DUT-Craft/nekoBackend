package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import top.foxball.nekobackend.datasource.jdbc.project.MindStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus
import top.foxball.nekobackend.service.project.ObjectItemCommentResponse
import top.foxball.nekobackend.service.project.ObjectItemCommentService
import top.foxball.nekobackend.service.project.ObjectItemResponse
import top.foxball.nekobackend.service.project.ObjectItemService
import top.foxball.nekobackend.service.project.ObjectItemUpdateResponse
import top.foxball.nekobackend.service.project.ObjectItemUpdateService
import top.foxball.nekobackend.service.project.MindResponse
import top.foxball.nekobackend.service.project.MindService
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder

/**
 * 首页聚合快照接口。
 *
 * 一次请求返回 { projects, ideas, projectUpdates, projectComments }，供首页首屏渲染，
 * 替代多次细粒度请求。本接口为公开接口（路径 /api/public 在 SecurityConfig 中 permitAll），
 * 仅聚合各资源的公开状态数据（项目 / 想法 / 动态 / 评论均只取已审核通过）。
 */
@RestController
@RequestMapping("/api/public")
class PublicSnapshotController(
    private val objectItemService: ObjectItemService,
    private val mindService: MindService,
    private val objectItemUpdateService: ObjectItemUpdateService,
    private val objectItemCommentService: ObjectItemCommentService,
    private val builder: ResponseBuilder,
) {

    /** 查询首页聚合快照。 */
    @GetMapping("/snapshot")
    fun snapshot(): ResponseEntity<Response> {
        val projects = objectItemService.findByStatus(ObjectItemStatus.APPROVED)
        val ideas = mindService.findByStatus(MindStatus.APPROVED)
        val projectUpdates = objectItemUpdateService.findApproved()
        val projectComments = objectItemCommentService.findApproved()

        data class DataSnapshot(
            val projects: List<ObjectItemResponse>,
            val ideas: List<MindResponse>,
            val projectUpdates: List<ObjectItemUpdateResponse>,
            val projectComments: List<ObjectItemCommentResponse>,
        )

        val rs = DataSnapshot(
            projects = projects,
            ideas = ideas,
            projectUpdates = projectUpdates,
            projectComments = projectComments,
        )
        return builder.ok().data(rs).build()
    }
}
