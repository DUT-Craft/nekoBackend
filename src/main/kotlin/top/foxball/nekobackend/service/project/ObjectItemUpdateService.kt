package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdateStatus
import java.time.LocalDateTime

/** 项目动态响应数据。 */
data class ObjectItemUpdateResponse(
    val id: Int?,
    val objectItemId: Int?,
    val title: String?,
    val content: String?,
    val imageUrl: String?,
    val status: ObjectItemUpdateStatus?,
    val createTime: LocalDateTime?,
    val updateTime: LocalDateTime?,
)

/** 项目动态服务，负责按项目条目查询已审核动态。 */
@Service
interface ObjectItemUpdateService {
    /**
     * 按项目条目查询动态列表。
     *
     * 公开列表默认只返回 [ObjectItemUpdateStatus.APPROVED]；
     * 若显式传入 [status]，则按指定状态过滤。
     */
    fun findByObjectItem(objectItemId: Int, status: ObjectItemUpdateStatus?): List<ObjectItemUpdateResponse>

    /**
     * 查询全部已审核通过的项目动态（跨项目，按 ID 升序）。
     *
     * 供首页聚合快照使用，仅返回 [ObjectItemUpdateStatus.APPROVED]。
     */
    fun findApproved(): List<ObjectItemUpdateResponse>
}
