package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationStatus
import java.time.LocalDateTime

/** 发起项目加入申请请求。objectItemId 取自路径参数 id，status 由后端固定为 PENDING。 */
data class JoinApplicationSaveRequest(
    val nickName: String = "",
    val mcId: String = "",
    val contact: String = "",
    val reason: String = "",
    /** 申请的岗位，对应项目招工需求 needMembers[].skill，可空。 */
    val skill: String? = null,
)

/** 加入申请响应数据。 */
data class JoinApplicationResponse(
    val id: Int?,
    val objectItemId: Int?,
    val nickName: String?,
    val mcId: String?,
    val contact: String?,
    val reason: String?,
    val skill: String?,
    val status: JoinApplicationStatus?,
    /** 拒绝理由，仅 REJECTED 状态下有值。 */
    val rejectReason: String? = null,
    val createTime: LocalDateTime?,
    val updateTime: LocalDateTime?,
    val trackingToken: String? = null,
)

/** 项目加入申请服务，负责按项目条目发起加入申请。 */
@Service
interface JoinApplicationService {
    /** 发起加入申请，固定进入待处理状态，等待项目发起者或管理员处理。 */
    fun create(objectItemId: Int, request: JoinApplicationSaveRequest): JoinApplicationResponse

    /** Verify an anonymous submission tracking token and return the current application status. */
    fun findTracked(objectItemId: Int, applicationId: Int, trackingToken: String): JoinApplicationResponse
}
