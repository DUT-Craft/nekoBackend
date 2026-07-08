package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdateStatus

/**
 * 项目动态管理请求（创建），携带项目控制密码做身份校验。
 *
 * [controlPassword] 用于每次请求的身份合法性校验；
 * [status] 可选，缺省时落库为 PENDING，项目方可在发布时直接指定为 APPROVED。
 */
data class ObjectItemUpdateManageCreateRequest(
    val controlPassword: String = "",
    val title: String = "",
    val content: String = "",
    val imageUrl: String? = null,
    val status: ObjectItemUpdateStatus? = ObjectItemUpdateStatus.PENDING,
)

/**
 * 项目动态管理请求（修改），携带项目控制密码做身份校验。
 *
 * 空值字段表示不修改对应属性。
 */
data class ObjectItemUpdateManageUpdateRequest(
    val controlPassword: String = "",
    val title: String? = null,
    val content: String? = null,
    val imageUrl: String? = null,
    val status: ObjectItemUpdateStatus? = null,
)

/**
 * 项目动态管理服务，基于项目控制密码对项目动态进行管理。
 *
 * 每个方法都会先通过 [ObjectItemManagementService.verify] 核对项目 ID + 项目控制密码，
 * 校验失败抛出 [top.foxball.nekobackend.handlder.ForbiddenException]；
 * 动态不存在或不属于该项目抛出 [top.foxball.nekobackend.handlder.ResourceNotFoundException]。
 */
@Service
interface ObjectItemUpdateManagementService {
    /**
     * 校验项目控制密码后查询该项目的动态列表。
     *
     * 与公开查询不同，管理端返回所有状态（含 PENDING）的动态；
     * 若传入 [status]，则按指定状态过滤。
     */
    fun list(
        objectItemId: Int,
        status: ObjectItemUpdateStatus?,
        request: ObjectItemManageVerifyRequest,
    ): List<ObjectItemUpdateResponse>

    /** 校验项目控制密码后发布新的项目动态。 */
    fun create(
        objectItemId: Int,
        request: ObjectItemUpdateManageCreateRequest,
    ): ObjectItemUpdateResponse

    /** 校验项目控制密码后修改指定的项目动态，空值字段表示不修改。 */
    fun update(
        objectItemId: Int,
        updateId: Int,
        request: ObjectItemUpdateManageUpdateRequest,
    ): ObjectItemUpdateResponse

    /**
     * 管理员审核指定的项目动态（不校验项目控制密码）。
     *
     * 鉴权由调用方（Controller 层 [top.foxball.nekobackend.security.permission.RequireRole]("ADMIN")）保证；
     * 本方法仅加载动态并改状态，不复核项目密码。动态不存在或不属于该项目抛出
     * [top.foxball.nekobackend.handlder.ResourceNotFoundException]。
     */
    fun reviewByAdmin(
        objectItemId: Int,
        updateId: Int,
        status: ObjectItemUpdateStatus,
    ): ObjectItemUpdateResponse

    /** 校验项目控制密码后软删除指定的项目动态（置为 DELETED）。 */
    fun delete(
        objectItemId: Int,
        updateId: Int,
        request: ObjectItemManageVerifyRequest,
    )
}
