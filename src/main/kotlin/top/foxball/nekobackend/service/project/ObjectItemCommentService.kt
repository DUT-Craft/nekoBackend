package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentStatus
import java.time.LocalDateTime

/** 公开发表项目评论请求。objectItemId 取自路径参数 id，status 由后端固定为 PENDING。 */
data class ObjectItemCommentSaveRequest(
    val nickName: String = "",
    val content: String = "",
)

/** 项目评论响应数据。 */
data class ObjectItemCommentResponse(
    val id: Int?,
    val objectItemId: Int?,
    val nickName: String?,
    val content: String?,
    val status: ObjectItemCommentStatus?,
    val createTime: LocalDateTime?,
    val updateTime: LocalDateTime?,
)

/** 项目评论服务，负责按项目条目查询评论与公开发表评论。 */
@Service
interface ObjectItemCommentService {
    /**
     * 按项目条目查询评论列表。
     *
     * 公开列表默认只返回 [ObjectItemCommentStatus.APPROVED]；
     * 若显式传入 [status]，则按指定状态过滤。
     */
    fun findByObjectItem(objectItemId: Int, status: ObjectItemCommentStatus?): List<ObjectItemCommentResponse>

    /**
     * 查询全部已审核通过的项目评论（跨项目，按 ID 升序）。
     *
     * 供首页聚合快照使用，仅返回 [ObjectItemCommentStatus.APPROVED]。
     */
    fun findApproved(): List<ObjectItemCommentResponse>

    /** 公开发表一条评论，固定进入待审核状态，审核通过后才会在公开列表展示。 */
    fun create(objectItemId: Int, request: ObjectItemCommentSaveRequest): ObjectItemCommentResponse
}
