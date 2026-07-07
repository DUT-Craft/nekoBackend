package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentStatus

/**
 * 项目评论审核请求，携带项目控制密码做身份校验。
 *
 * [status] 为目标审核状态（APPROVED / REJECTED / DELETED）。
 */
data class ObjectItemCommentManageStatusRequest(
    val controlPassword: String = "",
    val status: ObjectItemCommentStatus = ObjectItemCommentStatus.APPROVED,
)

/**
 * 项目评论管理服务，基于项目控制密码对项目评论进行审核。
 *
 * 每个方法都会先通过 [ObjectItemManagementService.verify] 核对项目 ID + 项目控制密码，
 * 校验失败抛出 [top.foxball.nekobackend.handlder.ForbiddenException]；
 * 评论不存在或不属于该项目抛出 [top.foxball.nekobackend.handlder.ResourceNotFoundException]。
 */
@Service
interface ObjectItemCommentManagementService {
    /**
     * 校验项目控制密码后查询该项目的评论列表。
     *
     * 与公开查询不同，管理端返回所有状态（含 PENDING）的评论；
     * 若传入 [status]，则按指定状态过滤。
     */
    fun list(
        objectItemId: Int,
        status: ObjectItemCommentStatus?,
        request: ObjectItemManageVerifyRequest,
    ): List<ObjectItemCommentResponse>

    /** 校验项目控制密码后审核指定的项目评论（PENDING → APPROVED/REJECTED/DELETED）。 */
    fun review(
        objectItemId: Int,
        commentId: Int,
        request: ObjectItemCommentManageStatusRequest,
    ): ObjectItemCommentResponse
}
