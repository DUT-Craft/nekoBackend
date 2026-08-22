package top.foxball.nekobackend.service.impl

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import jakarta.persistence.criteria.Predicate
import top.foxball.nekobackend.datasource.jdbc.project.Mind
import top.foxball.nekobackend.datasource.jdbc.project.MindRepository
import top.foxball.nekobackend.datasource.jdbc.project.MindStatus
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.ResourceNotFoundException
import top.foxball.nekobackend.security.SecurityContexts
import top.foxball.nekobackend.service.project.MindPageVO
import top.foxball.nekobackend.service.project.MindQueryRequest
import top.foxball.nekobackend.service.project.MindResponse
import top.foxball.nekobackend.service.project.MindSaveRequest
import top.foxball.nekobackend.service.project.MindService
import top.foxball.nekobackend.service.project.MindSortProperty
import top.foxball.nekobackend.service.project.MindUpdateRequest
import top.foxball.nekobackend.service.project.SortDirection
import top.foxball.nekobackend.service.project.SubmissionTrackingTokenService
import java.util.Locale

@Service
class MindServiceImpl(
    private val mindRepository: MindRepository,
    private val submissionTrackingTokenService: SubmissionTrackingTokenService,
) : MindService {

    @Transactional
    override fun save(request: MindSaveRequest): MindResponse {
        val saved = mindRepository.save(request.toEntity())
        val id = requireNotNull(saved.id) { "Saved mind id is missing." }
        return saved.toResponse(submissionTrackingTokenService.createIdeaToken(id))
    }

    @Transactional(readOnly = true)
    override fun findTracked(id: Int, trackingToken: String): MindResponse {
        val normalizedId = requirePositiveId(id)
        submissionTrackingTokenService.verifyIdeaToken(normalizedId, trackingToken)
        return findMind(normalizedId).toResponse()
    }

    @Transactional
    override fun saveBatch(requests: List<MindSaveRequest>): List<MindResponse> {
        validateBatchSize(requests, "批量保存想法不能为空")
        return mindRepository.saveAll(requests.map { it.toEntity() })
            .map { it.toResponse() }
    }

    @Transactional(readOnly = true)
    override fun findById(id: Int): MindResponse {
        val mind = findMind(id)
        // 非管理员只能查看审核通过的想法；查到其他状态时不泄露存在性。
        if (!SecurityContexts.isAdmin() && mind.status != MindStatus.APPROVED) {
            throw ResourceNotFoundException("想法不存在：$id")
        }
        return mind.toResponse()
    }

    @Transactional(readOnly = true)
    override fun query(request: MindQueryRequest): List<MindResponse> {
        return mindRepository.findAll(
            buildSpecification(request),
            Sort.by(Sort.Direction.ASC, MindSortProperty.ID.alias),
        )
            .map { it.toResponse() }
            .toList()
    }

    @Transactional(readOnly = true)
    override fun queryPage(request: MindQueryRequest, page: Int, size: Int, sort: String): MindPageVO {
        if (page < 0) {
            throw ParamErrorException("页码不能小于 0")
        }
        if (size <= 0) {
            throw ParamErrorException("每页条数必须大于 0")
        }
        if (size > MAX_PAGE_SIZE) {
            throw ParamErrorException("每页条数不能超过 $MAX_PAGE_SIZE 条")
        }
        val (property, direction) = parseSort(sort)

        val pageResult = mindRepository.findAll(
            buildSpecification(request),
            PageRequest.of(
                page,
                size,
                Sort.by(
                    if (direction == SortDirection.DESC) Sort.Direction.DESC else Sort.Direction.ASC,
                    property.alias,
                ),
            ),
        )

        return MindPageVO(
            content = pageResult.content.map { it.toResponse() },
            totalElements = pageResult.totalElements,
            totalPages = pageResult.totalPages,
            page = pageResult.number,
            size = size,
        )
    }

    private fun buildSpecification(request: MindQueryRequest): Specification<Mind> {
        val ids = normalizeIds(request.ids)
        val normalizedTitle = normalizeNullableText(request.title)
        val normalizedNickName = normalizeNullableText(request.nickName)
        val normalizedMcId = normalizeNullableText(request.mcId)
        val requestedStatuses = normalizeStatuses(request.status, request.statuses)
        // 管理员（带 JWT）：未传状态则不过滤（全部状态），传了则按传入过滤。
        // 非管理员：只能看到 APPROVED，可见集恒为「APPROVED」与「传入状态」的交集；
        //           未传状态时即 APPROVED，绝不返回 PENDING / REJECTED / DELETED。
        val visibleStatuses: Set<MindStatus> = if (SecurityContexts.isAdmin()) {
            requestedStatuses
        } else {
            if (requestedStatuses.isEmpty()) setOf(MindStatus.APPROVED)
            else requestedStatuses.intersect(setOf(MindStatus.APPROVED))
        }
        val filterByStatus = requestedStatuses.isNotEmpty() || !SecurityContexts.isAdmin()

        return Specification { root, _, criteriaBuilder ->
            val predicates = mutableListOf<Predicate>()

            if (!ids.isNullOrEmpty()) {
                predicates += root.get<Int>("id").`in`(ids)
            }
            normalizedTitle?.let {
                predicates += criteriaBuilder.like(
                    criteriaBuilder.lower(root.get("title")),
                    containsPattern(it),
                    LIKE_ESCAPE_CHAR,
                )
            }
            normalizedNickName?.let {
                predicates += criteriaBuilder.like(
                    criteriaBuilder.lower(root.get("nickName")),
                    containsPattern(it),
                    LIKE_ESCAPE_CHAR,
                )
            }
            if (filterByStatus) {
                predicates += root.get<MindStatus>("status").`in`(visibleStatuses)
            }
            normalizedMcId?.let {
                predicates += criteriaBuilder.equal(
                    criteriaBuilder.lower(root.get("mcId")),
                    it.lowercase(Locale.ROOT),
                )
            }

            criteriaBuilder.and(*predicates.toTypedArray())
        }
    }

    /** LIKE 转义符：与 [containsPattern] 配套传给 criteriaBuilder.like 的三参重载。 */
    private val LIKE_ESCAPE_CHAR = '\\'

    /** 生成"包含原文"的 LIKE 模式：转义 \% \_ \\，避免用户输入被当通配符放大结果集。 */
    private fun containsPattern(value: String): String {
        val escaped = value
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
        return "%${escaped.lowercase(Locale.ROOT)}%"
    }

    private fun parseSort(sort: String): Pair<MindSortProperty, SortDirection> {
        val parts = sort.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) {
            return MindSortProperty.CREATE_TIME to SortDirection.DESC
        }
        val property = MindSortProperty.from(parts[0])
            ?: throw ParamErrorException("不支持的排序字段：${parts[0]}，支持 id / createTime / updateTime")
        val direction = if (parts.size > 1) {
            SortDirection.from(parts[1])
                ?: throw ParamErrorException("不支持的排序方向：${parts[1]}，支持 asc / desc")
        } else {
            SortDirection.DESC
        }
        return property to direction
    }

    @Transactional(readOnly = true)
    override fun findByStatus(status: MindStatus): List<MindResponse> {
        // 非管理员按非公开状态查询时直接返回空，不泄露该状态数据是否存在。
        if (!SecurityContexts.isAdmin() && status != MindStatus.APPROVED) {
            return emptyList()
        }
        return mindRepository.findByStatus(status)
            .asSequence()
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    @Transactional(readOnly = true)
    override fun findByStatuses(statuses: List<MindStatus>): List<MindResponse> {
        val normalizedStatuses = normalizeRequiredStatuses(statuses)
        // 非管理员只能查询 APPROVED：把传入状态集与 APPROVED 取交集，交集为空直接返回。
        val visibleStatuses = if (SecurityContexts.isAdmin()) {
            normalizedStatuses
        } else {
            normalizedStatuses.intersect(setOf(MindStatus.APPROVED))
        }
        if (visibleStatuses.isEmpty()) {
            return emptyList()
        }
        return mindRepository.findByStatusIn(visibleStatuses)
            .asSequence()
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    @Transactional(readOnly = true)
    override fun countApproved(): Long {
        return mindRepository.countByStatus(MindStatus.APPROVED)
    }

    @Transactional
    override fun update(id: Int, request: MindUpdateRequest): MindResponse {
        val mind = findMind(id)
        mind.applyUpdate(request)
        return mindRepository.save(mind).toResponse()
    }

    @Transactional
    override fun updateBatch(requests: List<MindUpdateRequest>): List<MindResponse> {
        validateBatchSize(requests, "批量更新想法不能为空")

        val ids = requests.map {
            val id = it.id ?: throw ParamErrorException("批量更新时想法 ID 不能为空")
            requirePositiveId(id)
        }
        rejectDuplicateIds(ids, "批量更新不能包含重复想法 ID")

        val mindsById = mindRepository.findAllById(ids)
            .associateBy { it.id }
        val missingIds = ids.filter { mindsById[it] == null }
        if (missingIds.isNotEmpty()) {
            throw ResourceNotFoundException("想法不存在：${missingIds.joinToString(", ")}")
        }

        val minds = requests.map { request ->
            val mind = mindsById.getValue(request.id)
            mind.applyUpdate(request)
            mind
        }

        return mindRepository.saveAll(minds)
            .map { it.toResponse() }
    }

    @Transactional
    override fun delete(id: Int) {
        mindRepository.delete(findMind(id))
    }

    @Transactional
    override fun deleteBatch(ids: List<Int>) {
        val normalizedIds = normalizeBatchIds(ids, "批量删除想法不能为空")
        val mindsById = mindRepository.findAllById(normalizedIds)
            .associateBy { it.id }
        val missingIds = normalizedIds.filter { mindsById[it] == null }
        if (missingIds.isNotEmpty()) {
            throw ResourceNotFoundException("想法不存在：${missingIds.joinToString(", ")}")
        }

        val minds = normalizedIds.map { mindsById.getValue(it) }
        mindRepository.deleteAll(minds)
    }

    private fun MindSaveRequest.toEntity(): Mind {
        return Mind().also {
            it.title = requireText(title, "想法标题不能为空", MAX_TITLE_LENGTH, "想法标题不能超过 $MAX_TITLE_LENGTH 个字符")
            it.nickName = normalizeNullableText(nickName, MAX_NICK_NAME_LENGTH, "提交者昵称不能超过 $MAX_NICK_NAME_LENGTH 个字符")
            // 公开投稿接口（/api/project/** 全量 permitAll）不允许客户端自选状态，
            // 强制进入待审核，避免投稿者绕过审核直接以 APPROVED 上架。
            it.status = MindStatus.PENDING
            it.content = normalizeNullableText(content, MAX_CONTENT_LENGTH, "想法内容不能超过 $MAX_CONTENT_LENGTH 个字符")
            it.mcId = normalizeNullableText(mcId, MAX_MC_ID_LENGTH, "提交者 Minecraft ID 不能超过 $MAX_MC_ID_LENGTH 个字符")
        }
    }

    private fun Mind.applyUpdate(request: MindUpdateRequest) {
        request.title?.let {
            title = requireText(it, "想法标题不能为空", MAX_TITLE_LENGTH, "想法标题不能超过 $MAX_TITLE_LENGTH 个字符")
        }
        request.nickName?.let {
            nickName = normalizeNullableText(it, MAX_NICK_NAME_LENGTH, "提交者昵称不能超过 $MAX_NICK_NAME_LENGTH 个字符")
        }
        request.status?.let { status = it }
        request.content?.let {
            content = normalizeNullableText(it, MAX_CONTENT_LENGTH, "想法内容不能超过 $MAX_CONTENT_LENGTH 个字符")
        }
        request.mcId?.let {
            mcId = normalizeNullableText(it, MAX_MC_ID_LENGTH, "提交者 Minecraft ID 不能超过 $MAX_MC_ID_LENGTH 个字符")
        }
    }

    private fun findMind(id: Int): Mind {
        return mindRepository.findById(requirePositiveId(id))
            .orElseThrow { ResourceNotFoundException("想法不存在") }
    }

    private fun requirePositiveId(id: Int): Int {
        if (id <= 0) {
            throw ParamErrorException("想法 ID 必须大于 0")
        }
        return id
    }

    private fun normalizeIds(ids: List<Int>?): List<Int>? {
        if (ids == null) {
            return null
        }
        return ids.map { requirePositiveId(it) }
            .distinct()
            .takeIf { it.isNotEmpty() }
    }

    private fun normalizeBatchIds(ids: List<Int>, emptyMessage: String): List<Int> {
        validateBatchSize(ids, emptyMessage)
        val normalizedIds = ids.map { requirePositiveId(it) }
        rejectDuplicateIds(normalizedIds, "批量操作不能包含重复想法 ID")
        return normalizedIds
    }

    private fun rejectDuplicateIds(ids: List<Int>, message: String) {
        val duplicateIds = ids.groupingBy { it }.eachCount()
            .filterValues { it > 1 }
            .keys
        if (duplicateIds.isNotEmpty()) {
            throw ParamErrorException("$message：${duplicateIds.joinToString(", ")}")
        }
    }

    private fun normalizeStatuses(status: MindStatus?, statuses: List<MindStatus>?): Set<MindStatus> {
        return (listOfNotNull(status) + statuses.orEmpty()).toSet()
    }

    private fun normalizeRequiredStatuses(statuses: List<MindStatus>): List<MindStatus> {
        validateBatchSize(statuses, "批量查询状态不能为空")
        return statuses.distinct()
    }

    private fun <T> validateBatchSize(items: List<T>, emptyMessage: String) {
        if (items.isEmpty()) {
            throw ParamErrorException(emptyMessage)
        }
        if (items.size > MAX_BATCH_SIZE) {
            throw ParamErrorException("单次批量操作不能超过 $MAX_BATCH_SIZE 条")
        }
    }

    private fun requireText(
        value: String,
        blankMessage: String,
        maxLength: Int,
        tooLongMessage: String,
    ): String {
        val normalized = value.trim()
        if (normalized.isBlank()) {
            throw ParamErrorException(blankMessage)
        }
        if (normalized.length > maxLength) {
            throw ParamErrorException(tooLongMessage)
        }
        return normalized
    }

    private fun normalizeNullableText(value: String?): String? {
        return value?.trim()?.ifBlank { null }
    }

    private fun normalizeNullableText(value: String?, maxLength: Int, tooLongMessage: String): String? {
        val normalized = normalizeNullableText(value)
        if (normalized != null && normalized.length > maxLength) {
            throw ParamErrorException(tooLongMessage)
        }
        return normalized
    }

    private fun Mind.toResponse(trackingToken: String? = null): MindResponse {
        return MindResponse(
            id = id,
            title = title,
            nickName = nickName,
            status = status,
            content = content,
            mcId = mcId,
            createTime = createTime,
            updateTime = updateTime,
            trackingToken = trackingToken,
        )
    }

    private companion object {
        private const val MAX_BATCH_SIZE = 100
        private const val MAX_TITLE_LENGTH = 128
        private const val MAX_NICK_NAME_LENGTH = 64
        private const val MAX_MC_ID_LENGTH = 64
        private const val MAX_PAGE_SIZE = 100

        /** 单条想法内容上限（防超长文本无限入库）。 */
        private const val MAX_CONTENT_LENGTH = 20000
    }
}
