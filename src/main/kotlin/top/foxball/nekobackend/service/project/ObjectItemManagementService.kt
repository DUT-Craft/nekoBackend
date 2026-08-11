package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus

/**
 * 项目管理身份校验请求，仅需提供项目控制密码。
 *
 * 用于不需要修改项目字段的管理操作（例如核对密码后查看详情、删除）。
 */
data class ObjectItemManageVerifyRequest(
    /** 项目控制密码，每次请求都需要核对以校验操作合法性。 */
    val controlPassword: String = "",
)

/**
 * 项目信息修改请求（使用项目密码校验）。
 *
 * [controlPassword] 用于每次请求的身份合法性校验；
 * 其余字段为可选更新项，null 表示不修改对应属性。
 * 不包含控制密码本身的修改——修改密码请使用 [ObjectItemPasswordChangeRequest]。
 */
data class ObjectItemManageUpdateRequest(
    /** 项目控制密码，每次请求都需要核对以校验操作合法性。 */
    val controlPassword: String = "",
    val title: String? = null,
    val type: String? = null,
    val introduction: String? = null,
    val description: String? = null,
    val status: ObjectItemStatus? = null,
    val leader: String? = null,
    val needMembers: List<NeedMemberItemRequest>? = null,
    val tags: List<String>? = null,
    val leaderMcId: String? = null,
    val contactInformation: String? = null,
    val coverImageUrl: String? = null,
    val progress: Int? = null,
)

/** 项目控制密码修改请求。 */
data class ObjectItemPasswordChangeRequest(
    /** 当前控制密码，用于身份校验。 */
    val controlPassword: String = "",
    /** 新控制密码，不能为空（避免清空后失去唯一管理凭证导致项目无法再被管理）。 */
    val newControlPassword: String? = null,
)

/**
 * 项目管理服务，基于项目控制密码对项目进行身份校验后的管理操作。
 *
 * 与公开投稿 / 查询接口（[ObjectItemService]）不同，本服务面向项目发起者自身的管理场景：
 * 每个方法都会先核对请求携带的项目控制密码，校验失败抛出
 * [top.foxball.nekobackend.handlder.ForbiddenException]，
 * 项目不存在则抛出 [top.foxball.nekobackend.handlder.ResourceNotFoundException]。
 */
@Service
interface ObjectItemManagementService {
    /** 校验项目控制密码，通过后返回项目详情。 */
    fun verify(id: Int, request: ObjectItemManageVerifyRequest): ObjectItemResponse

    /** 校验项目控制密码后修改项目信息。 */
    fun update(id: Int, request: ObjectItemManageUpdateRequest): ObjectItemResponse

    /** 校验当前项目控制密码后替换为新控制密码。 */
    fun changePassword(id: Int, request: ObjectItemPasswordChangeRequest): ObjectItemResponse

    /** 校验项目控制密码后将项目标记为已删除（软删除）。 */
    fun delete(id: Int, request: ObjectItemManageVerifyRequest): ObjectItemResponse
}
