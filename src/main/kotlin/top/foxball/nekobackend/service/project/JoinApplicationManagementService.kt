package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationStatus

/**
 * 拒绝加入申请请求，携带项目控制密码做身份校验，并可选填写拒绝理由。
 *
 * [rejectReason] 为可选，便于反馈给申请人；不填则置空（清除历史理由）。
 */
data class JoinApplicationRejectRequest(
    val controlPassword: String = "",
    val rejectReason: String? = null,
)

/**
 * 项目加入申请管理服务，基于项目控制密码对加入申请进行审核。
 *
 * 每个方法都会先通过 [ObjectItemManagementService.verify] 核对项目 ID + 项目控制密码，
 * 校验失败抛出 [top.foxball.nekobackend.handlder.ForbiddenException]；
 * 申请不存在或不属于该项目抛出 [top.foxball.nekobackend.handlder.ResourceNotFoundException]。
 */
@Service
interface JoinApplicationManagementService {
    /**
     * 校验项目控制密码后查询该项目的加入申请列表。
     *
     * 与公开查询不同，管理端返回所有状态（含 PENDING）的申请；
     * 若传入 [status]，则按指定状态过滤。
     */
    fun list(
        objectItemId: Int,
        status: JoinApplicationStatus?,
        request: ObjectItemManageVerifyRequest,
    ): List<JoinApplicationResponse>

    /** 总管理员已通过 JWT 鉴权后查询指定项目的加入申请。 */
    fun listByAdmin(
        objectItemId: Int,
        status: JoinApplicationStatus?,
    ): List<JoinApplicationResponse>

    /** 校验项目控制密码后通过指定的加入申请（置为 ACCEPTED）。 */
    fun accept(
        objectItemId: Int,
        applicationId: Int,
        request: ObjectItemManageVerifyRequest,
    ): JoinApplicationResponse

    /** 总管理员已通过 JWT 鉴权后同意指定加入申请。 */
    fun acceptByAdmin(
        objectItemId: Int,
        applicationId: Int,
    ): JoinApplicationResponse

    /** 校验项目控制密码后拒绝指定的加入申请（置为 REJECTED），可附带拒绝理由反馈给申请人。 */
    fun reject(
        objectItemId: Int,
        applicationId: Int,
        request: JoinApplicationRejectRequest,
    ): JoinApplicationResponse

    /** 总管理员已通过 JWT 鉴权后拒绝指定加入申请。 */
    fun rejectByAdmin(
        objectItemId: Int,
        applicationId: Int,
        rejectReason: String?,
    ): JoinApplicationResponse
}
