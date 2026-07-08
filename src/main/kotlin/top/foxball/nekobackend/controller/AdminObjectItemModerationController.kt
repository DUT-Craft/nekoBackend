package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.PatchMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdateStatus
import top.foxball.nekobackend.security.permission.RequireRole
import top.foxball.nekobackend.service.project.ObjectItemCommentManagementService
import top.foxball.nekobackend.service.project.ObjectItemUpdateManagementService
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder

/**
 * 全局管理员内容审核接口（项目评论 / 项目动态）。
 *
 * 与 [/api/admin/project/object-items] 下的项目方审核接口（基于 controlPassword）不同，
 * 本控制器面向全局管理员：通过 JWT 鉴权 + [RequireRole]("ADMIN") 校验，
 * 让管理员无需项目控制密码即可直接审核评论 / 动态。
 */
@RestController
@RequestMapping("/api/admin/object-items")
@RequireRole("ADMIN")
class AdminObjectItemModerationController(
    private val objectItemCommentManagementService: ObjectItemCommentManagementService,
    private val objectItemUpdateManagementService: ObjectItemUpdateManagementService,
    private val builder: ResponseBuilder,
) {

    /** 管理员审核项目评论（PENDING → APPROVED/REJECTED/DELETED），走 JWT 鉴权。 */
    @PatchMapping("/{id}/comments/{commentId}/status")
    fun reviewComment(
        @PathVariable id: Int,
        @PathVariable commentId: Int,
        @RequestBody request: CommentStatusRequest,
    ): ResponseEntity<Response> {
        val comment = objectItemCommentManagementService.reviewByAdmin(id, commentId, request.status)
        return builder.ok().data(comment).build()
    }

    /** 管理员审核项目动态（PENDING → APPROVED/REJECTED/DELETED），走 JWT 鉴权。 */
    @PatchMapping("/{id}/updates/{updateId}/status")
    fun reviewUpdate(
        @PathVariable id: Int,
        @PathVariable updateId: Int,
        @RequestBody request: UpdateStatusRequest,
    ): ResponseEntity<Response> {
        val update = objectItemUpdateManagementService.reviewByAdmin(id, updateId, request.status)
        return builder.ok().data(update).build()
    }

    /** 项目评论审核请求体，仅含目标状态。 */
    data class CommentStatusRequest(
        val status: ObjectItemCommentStatus = ObjectItemCommentStatus.APPROVED,
    )

    /** 项目动态审核请求体，仅含目标状态。 */
    data class UpdateStatusRequest(
        val status: ObjectItemUpdateStatus = ObjectItemUpdateStatus.APPROVED,
    )
}
