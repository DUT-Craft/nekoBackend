package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service
import top.foxball.nekobackend.datasource.jdbc.project.MindStatus
import java.time.LocalDateTime

/** 想法保存请求。 */
data class MindSaveRequest(
    val title: String = "",
    val nickName: String? = null,
    val status: MindStatus? = MindStatus.PENDING,
    val content: String? = null,
    val mcId: String? = null,
)

/** 想法批量保存请求。 */
data class MindBatchSaveRequest(
    val items: List<MindSaveRequest> = emptyList(),
)

/**
 * 想法更新请求。
 *
 * 空值字段表示不修改对应属性；批量更新时 [id] 必填。
 */
data class MindUpdateRequest(
    val id: Int? = null,
    val title: String? = null,
    val nickName: String? = null,
    val status: MindStatus? = null,
    val content: String? = null,
    val mcId: String? = null,
)

/** 想法批量更新请求。 */
data class MindBatchUpdateRequest(
    val items: List<MindUpdateRequest> = emptyList(),
)

/** 想法批量删除请求。 */
data class MindBatchDeleteRequest(
    val ids: List<Int> = emptyList(),
)

/** 想法查询请求，支持按批量 ID、单个状态、多个状态和常用字段过滤。 */
data class MindQueryRequest(
    val ids: List<Int>? = null,
    val title: String? = null,
    val nickName: String? = null,
    val status: MindStatus? = null,
    val statuses: List<MindStatus>? = null,
    val mcId: String? = null,
)

/** 想法响应数据，与前端 MindVO 对齐。 */
data class MindResponse(
    val id: Int?,
    val title: String?,
    val nickName: String?,
    val status: MindStatus?,
    val content: String?,
    val mcId: String?,
    val createTime: LocalDateTime?,
    val updateTime: LocalDateTime?,
    val trackingToken: String? = null,
)

/** 想法分页响应，对应前端 MindPageVO。 */
data class MindPageVO(
    val content: List<MindResponse>,
    val totalElements: Long,
    val totalPages: Int,
    val page: Int,
    val size: Int,
)

/** 想法可排序字段。 */
enum class MindSortProperty(val alias: String) {
    ID("id"),
    CREATE_TIME("createTime"),
    UPDATE_TIME("updateTime"),
    ;

    companion object {
        fun from(value: String): MindSortProperty? =
            entries.firstOrNull { it.alias.equals(value, ignoreCase = true) }
    }
}

/** 排序方向。 */
enum class SortDirection {
    ASC,
    DESC,
    ;

    companion object {
        fun from(value: String): SortDirection? =
            entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
    }
}

/** 想法服务，负责想法的保存、删除、更新和查询，均支持单个与批量操作。 */
@Service
interface MindService {
    /** 保存单个想法。 */
    fun save(request: MindSaveRequest): MindResponse

    /** Verify an anonymous submission tracking token and return its current status. */
    fun findTracked(id: Int, trackingToken: String): MindResponse

    /** 批量保存想法。 */
    fun saveBatch(requests: List<MindSaveRequest>): List<MindResponse>

    /** 查询单个想法详情。 */
    fun findById(id: Int): MindResponse

    /** 查询想法列表，支持批量 ID、单个状态、多个状态和字段过滤。 */
    fun query(request: MindQueryRequest): List<MindResponse>

    /**
     * 分页查询想法列表，支持排序。
     *
     * page 从 0 开始；sort 格式为 "属性,方向"（默认 createTime,desc）。
     */
    fun queryPage(request: MindQueryRequest, page: Int, size: Int, sort: String): MindPageVO

    /** 按单个想法状态查询对应记录。 */
    fun findByStatus(status: MindStatus): List<MindResponse>

    /** 按多个想法状态批量查询对应记录。 */
    fun findByStatuses(statuses: List<MindStatus>): List<MindResponse>

    /** 查询审核通过的想法总数。 */
    fun countApproved(): Long

    /** 更新单个想法。 */
    fun update(id: Int, request: MindUpdateRequest): MindResponse

    /** 批量更新想法。 */
    fun updateBatch(requests: List<MindUpdateRequest>): List<MindResponse>

    /** 删除单个想法。 */
    fun delete(id: Int)

    /** 批量删除想法。 */
    fun deleteBatch(ids: List<Int>)
}
