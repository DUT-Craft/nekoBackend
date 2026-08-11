package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus

/** 项目招募成员需求请求。 */
data class NeedMemberItemRequest(
    val skill: String = "",
    val number: Long? = null,
    val context: String? = null,
)

/** 项目招募成员需求响应。 */
data class NeedMemberItemResponse(
    val skill: String?,
    val number: Long?,
    val context: String?,
)

/** 项目条目保存请求。 */
data class ObjectItemSaveRequest(
    val title: String = "",
    val type: String = "",
    val introduction: String? = null,
    val description: String? = null,
    var status: ObjectItemStatus? = ObjectItemStatus.PENDING,
    val leader: String? = null,
    val needMembers: List<NeedMemberItemRequest>? = null,
    val tags: List<String>? = null,
    val leaderMcId: String? = null,
    val contactInformation: String? = null,
    val coverImageUrl: String? = null,
    val progress: Int? = null,
    val controlPassword: String? = null,
)

/** 项目条目批量保存请求。 */
data class ObjectItemBatchSaveRequest(
    val items: List<ObjectItemSaveRequest> = emptyList(),
)

/**
 * 项目条目更新请求。
 *
 * 空值字段表示不修改对应属性；批量更新时 [id] 必填。
 */
data class ObjectItemUpdateRequest(
    val id: Int? = null,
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
    val controlPassword: String? = null,
)

/** 项目条目批量更新请求。 */
data class ObjectItemBatchUpdateRequest(
    val items: List<ObjectItemUpdateRequest> = emptyList(),
)

/** 项目条目批量删除请求。 */
data class ObjectItemBatchDeleteRequest(
    val ids: List<Int> = emptyList(),
)

/** 项目条目查询请求，支持按批量 ID 和常用字段过滤。 */
data class ObjectItemQueryRequest(
    val ids: List<Int>? = null,
    val title: String? = null,
    val type: String? = null,
    val status: ObjectItemStatus? = null,
    val statuses: List<ObjectItemStatus>? = null,
    val leader: String? = null,
    val leaderMcId: String? = null,
    val tags: List<String>? = null,
)

/** 项目条目响应数据，不返回控制密码明文。 */
data class ObjectItemResponse(
    val id: Int?,
    val title: String?,
    val type: String?,
    val introduction: String?,
    val description: String?,
    val status: ObjectItemStatus?,
    val leader: String?,
    val needMembers: List<NeedMemberItemResponse>,
    val tags: List<String>,
    val leaderMcId: String?,
    val contactInformation: String?,
    val coverImageUrl: String?,
    val progress: Int?,
    val hasControlPassword: Boolean,
)

/** 项目条目分页响应。 */
data class ObjectItemPageVO(
    val content: List<ObjectItemResponse>,
    val totalElements: Long,
    val totalPages: Int,
    val page: Int,
    val size: Int,
)

/** 项目条目可排序字段。 */
enum class ObjectItemSortProperty(val alias: String) {
    ID("id"),
    ;

    companion object {
        fun from(value: String): ObjectItemSortProperty? =
            entries.firstOrNull { it.alias.equals(value, ignoreCase = true) }
    }
}

/** 项目条目服务，负责项目条目的保存、批量保存、查询、批量查询、更新和批量更新。 */
@Service
interface ObjectItemService {
    /** 保存单个项目条目。 */
    fun save(request: ObjectItemSaveRequest): ObjectItemResponse

    /** 批量保存项目条目。 */
    fun saveBatch(requests: List<ObjectItemSaveRequest>): List<ObjectItemResponse>

    /** 查询单个项目条目详情。 */
    fun findById(id: Int): ObjectItemResponse

    /** 查询项目条目列表，支持批量 ID 查询和字段过滤。 */
    fun query(request: ObjectItemQueryRequest): List<ObjectItemResponse>

    /**
     * 分页查询项目条目列表，支持排序。
     *
     * page 从 0 开始；sort 格式为 "属性,方向"（默认 id,desc）。
     */
    fun queryPage(request: ObjectItemQueryRequest, page: Int, size: Int, sort: String): ObjectItemPageVO

    /** 按项目状态查询对应的项目条目。 */
    fun findByStatus(status: ObjectItemStatus): List<ObjectItemResponse>

    /** 查询制作中的项目条目总数。 */
    fun countInProgress(): Long

    /** 更新单个项目条目。 */
    fun update(id: Int, request: ObjectItemUpdateRequest): ObjectItemResponse

    /** 批量更新项目条目。 */
    fun updateBatch(requests: List<ObjectItemUpdateRequest>): List<ObjectItemResponse>

    /** 批量软删除项目条目（置为 DELETED）。不存在的 ID 抛出 [top.foxball.nekobackend.handlder.ResourceNotFoundException]。 */
    fun deleteBatch(ids: List<Int>)
}
