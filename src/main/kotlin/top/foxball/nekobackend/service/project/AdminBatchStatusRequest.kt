package top.foxball.nekobackend.service.project

/**
 * 管理员批量改状态请求，仅含目标 ID 列表与目标状态。
 *
 * 与项目方批量更新请求（携带 controlPassword、可改多字段）区分：
 * 本请求体只用于管理员 JWT 鉴权下的批量状态变更，[status] 为目标状态枚举。
 *
 * @param T 状态枚举类型（[top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus]
 *           或 [top.foxball.nekobackend.datasource.jdbc.project.MindStatus]）。
 */
data class AdminBatchStatusRequest<T>(
    val ids: List<Int> = emptyList(),
    val status: T,
)
