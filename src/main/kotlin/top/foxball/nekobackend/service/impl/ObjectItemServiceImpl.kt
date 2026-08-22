package top.foxball.nekobackend.service.impl

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.data.domain.PageRequest
import org.springframework.data.domain.Sort
import org.springframework.data.jpa.domain.Specification
import jakarta.persistence.criteria.JoinType
import jakarta.persistence.criteria.Predicate
import top.foxball.nekobackend.datasource.jdbc.project.NeedMemberItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.ResourceNotFoundException
import top.foxball.nekobackend.security.SecurityContexts
import top.foxball.nekobackend.service.project.*
import java.util.*

@Service
class ObjectItemServiceImpl(
    private val objectItemRepository: ObjectItemRepository,
    private val passwordEncoder: PasswordEncoder,
) : ObjectItemService {

    @Transactional
    override fun save(request: ObjectItemSaveRequest): ObjectItemResponse {
        val entity = request.toEntity()
        entity.controlPassword = passwordEncoder.encode(
            ProjectControlPasswordPolicy.normalizeAndValidate(request.controlPassword),
        )
        return objectItemRepository.save(entity).toResponse()
    }

    @Transactional
    override fun saveBatch(requests: List<ObjectItemSaveRequest>): List<ObjectItemResponse> {
        validateBatchSize(requests, "批量保存项目条目不能为空")
        val entities = requests.map { request ->
            request.toEntity().also {
                it.controlPassword = passwordEncoder.encode(
                    ProjectControlPasswordPolicy.normalizeAndValidate(request.controlPassword),
                )
            }
        }
        return objectItemRepository.saveAll(entities)
            .map { it.toResponse() }
    }

    @Transactional(readOnly = true)
    override fun findById(id: Int): ObjectItemResponse {
        val item = findObjectItem(id)
        // 非管理员只能查看公开状态项目；查到非公开状态时不泄露存在性。
        if (!SecurityContexts.isAdmin() && item.status !in PUBLIC_STATUSES) {
            throw ResourceNotFoundException("项目条目不存在：$id")
        }
        return item.toResponse()
    }

    @Transactional(readOnly = true)
    override fun query(request: ObjectItemQueryRequest): List<ObjectItemResponse> {
        return objectItemRepository.findAll(
            buildSpecification(request),
            Sort.by(Sort.Direction.ASC, ObjectItemSortProperty.ID.alias),
        )
            .map { it.toResponse() }
            .toList()
    }

    @Transactional(readOnly = true)
    override fun queryPage(request: ObjectItemQueryRequest, page: Int, size: Int, sort: String): ObjectItemPageVO {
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

        val pageResult = objectItemRepository.findAll(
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

        return ObjectItemPageVO(
            content = pageResult.content.map { it.toResponse() },
            totalElements = pageResult.totalElements,
            totalPages = pageResult.totalPages,
            page = pageResult.number,
            size = size,
        )
    }

    private fun buildSpecification(request: ObjectItemQueryRequest): Specification<ObjectItem> {
        val ids = normalizeIds(request.ids)
        val normalizedTitle = normalizeNullableText(request.title)
        val normalizedType = normalizeNullableText(request.type)
        val normalizedLeader = normalizeNullableText(request.leader)
        val normalizedLeaderMcId = normalizeNullableText(request.leaderMcId)
        val normalizedTags = cleanTags(request.tags)
        val requestedStatuses = normalizeStatuses(request.status, request.statuses)
        // 管理员（带 JWT）：未传状态则不过滤（全部状态），传了则按传入过滤。
        // 非管理员：只能看到公开状态，可见集恒为「公开状态」与「传入状态」的交集；
        //           未传状态时即公开状态全集，绝不返回 PENDING / REJECTED / DELETED。
        val visibleStatuses: Set<ObjectItemStatus> = if (SecurityContexts.isAdmin()) {
            requestedStatuses
        } else {
            if (requestedStatuses.isEmpty()) PUBLIC_STATUSES else requestedStatuses.intersect(PUBLIC_STATUSES)
        }
        val filterByStatus = requestedStatuses.isNotEmpty() || !SecurityContexts.isAdmin()

        return Specification { root, query, criteriaBuilder ->
            query.distinct(true)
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
            normalizedType?.let {
                predicates += criteriaBuilder.equal(
                    criteriaBuilder.lower(root.get("type")),
                    it.lowercase(Locale.ROOT),
                )
            }
            if (filterByStatus) {
                predicates += root.get<ObjectItemStatus>("status").`in`(visibleStatuses)
            }
            normalizedLeader?.let {
                predicates += criteriaBuilder.like(
                    criteriaBuilder.lower(root.get("leader")),
                    containsPattern(it),
                    LIKE_ESCAPE_CHAR,
                )
            }
            normalizedLeaderMcId?.let {
                predicates += criteriaBuilder.equal(
                    criteriaBuilder.lower(root.get("leaderMcId")),
                    it.lowercase(Locale.ROOT),
                )
            }
            normalizedTags.forEach { tag ->
                val tagJoin = root.join<ObjectItem, String>("tags", JoinType.INNER)
                predicates += criteriaBuilder.equal(
                    criteriaBuilder.lower(tagJoin),
                    tag.lowercase(Locale.ROOT),
                )
            }

            criteriaBuilder.and(*predicates.toTypedArray())
        }
    }

    /** 合并单状态 [status] 与多状态 [statuses] 为去重集合，两者均为空时返回空集表示不过滤。 */
    private fun normalizeStatuses(status: ObjectItemStatus?, statuses: List<ObjectItemStatus>?): Set<ObjectItemStatus> {
        return (listOfNotNull(status) + statuses.orEmpty()).toSet()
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

    private fun parseSort(sort: String): Pair<ObjectItemSortProperty, SortDirection> {
        val parts = sort.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) {
            return ObjectItemSortProperty.ID to SortDirection.DESC
        }
        val property = ObjectItemSortProperty.from(parts[0])
            ?: throw ParamErrorException("不支持的排序字段：${parts[0]}，支持 id")
        val direction = if (parts.size > 1) {
            SortDirection.from(parts[1])
                ?: throw ParamErrorException("不支持的排序方向：${parts[1]}，支持 asc / desc")
        } else {
            SortDirection.DESC
        }
        return property to direction
    }

    @Transactional(readOnly = true)
    override fun findByStatus(status: ObjectItemStatus): List<ObjectItemResponse> {
        // 非管理员按非公开状态查询时直接返回空，不泄露该状态数据是否存在。
        if (!SecurityContexts.isAdmin() && status !in PUBLIC_STATUSES) {
            return emptyList()
        }
        return objectItemRepository.findByStatus(status)
            .asSequence()
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    @Transactional(readOnly = true)
    override fun countInProgress(): Long {
        return objectItemRepository.countByStatus(ObjectItemStatus.IN_PROGRESS)
    }

    @Transactional
    override fun update(id: Int, request: ObjectItemUpdateRequest): ObjectItemResponse {
        val objectItem = findObjectItem(id)
        objectItem.applyUpdate(request)
        return objectItemRepository.save(objectItem).toResponse()
    }

    @Transactional
    override fun updateBatch(requests: List<ObjectItemUpdateRequest>): List<ObjectItemResponse> {
        validateBatchSize(requests, "批量更新项目条目不能为空")

        val ids = requests.map {
            val id = it.id ?: throw ParamErrorException("批量更新时项目条目 ID 不能为空")
            requirePositiveId(id)
        }
        val duplicateIds = ids.groupingBy { it }.eachCount()
            .filterValues { it > 1 }
            .keys
        if (duplicateIds.isNotEmpty()) {
            throw ParamErrorException("批量更新不能包含重复项目条目 ID：${duplicateIds.joinToString(", ")}")
        }

        val objectItemsById = objectItemRepository.findAllById(ids)
            .associateBy { it.id }
        val missingIds = ids.filter { objectItemsById[it] == null }
        if (missingIds.isNotEmpty()) {
            throw ResourceNotFoundException("项目条目不存在：${missingIds.joinToString(", ")}")
        }

        val objectItems = requests.map { request ->
            val objectItem = objectItemsById.getValue(request.id)
            objectItem.applyUpdate(request)
            objectItem
        }

        return objectItemRepository.saveAll(objectItems)
            .map { it.toResponse() }
    }

    @Transactional
    override fun deleteBatch(ids: List<Int>) {
        // 软删除：复用批量更新的去重 / 存在性校验，将每个项目置为 DELETED。
        validateBatchSize(ids, "批量删除项目条目不能为空")
        val deleteRequests = ids.map { ObjectItemUpdateRequest(id = it, status = ObjectItemStatus.DELETED) }
        updateBatch(deleteRequests)
    }

    private fun ObjectItemSaveRequest.toEntity(): ObjectItem {
        return ObjectItem().also {
            it.title = requireText(title, "项目标题不能为空", MAX_TITLE_LENGTH, "项目标题不能超过 $MAX_TITLE_LENGTH 个字符")
            it.type = requireText(type, "项目类型不能为空", MAX_TYPE_LENGTH, "项目类型不能超过 $MAX_TYPE_LENGTH 个字符")
            it.introduction = normalizeNullableText(introduction, MAX_INTRODUCTION_LENGTH, "项目简介不能超过 $MAX_INTRODUCTION_LENGTH 个字符")
            it.description = normalizeNullableText(
                description,
                MAX_DESCRIPTION_LENGTH,
                "项目详细介绍不能超过 $MAX_DESCRIPTION_LENGTH 个字符",
            )
            // 公开投稿接口（/api/project/** 全量 permitAll）不允许客户端自选状态，
            // 强制进入待审核，避免投稿者绕过审核直接落库 APPROVED / IN_PROGRESS 等终态。
            it.status = ObjectItemStatus.PENDING
            it.leader = normalizeNullableText(leader, MAX_LEADER_LENGTH, "项目负责人不能超过 $MAX_LEADER_LENGTH 个字符")
            it.needMembers = cleanNeedMembers(needMembers).toMutableList()
            it.tags = cleanTags(tags).toMutableList()
            it.leaderMcId = normalizeNullableText(leaderMcId, MAX_LEADER_MC_ID_LENGTH, "负责人 Minecraft ID 不能超过 $MAX_LEADER_MC_ID_LENGTH 个字符")
            it.contactInformation = normalizeNullableText(
                contactInformation,
                MAX_CONTACT_INFORMATION_LENGTH,
                "联系方式不能超过 $MAX_CONTACT_INFORMATION_LENGTH 个字符",
            )
            it.coverImageUrl = normalizeNullableText(
                coverImageUrl,
                MAX_COVER_IMAGE_URL_LENGTH,
                "Project cover image URL must not exceed $MAX_COVER_IMAGE_URL_LENGTH characters.",
            )
            it.progress = normalizeProgress(progress)
        }
    }

    private fun ObjectItem.applyUpdate(request: ObjectItemUpdateRequest) {
        request.title?.let {
            title = requireText(it, "项目标题不能为空", MAX_TITLE_LENGTH, "项目标题不能超过 $MAX_TITLE_LENGTH 个字符")
        }
        request.type?.let {
            type = requireText(it, "项目类型不能为空", MAX_TYPE_LENGTH, "项目类型不能超过 $MAX_TYPE_LENGTH 个字符")
        }
        request.introduction?.let {
            introduction = normalizeNullableText(it, MAX_INTRODUCTION_LENGTH, "项目简介不能超过 $MAX_INTRODUCTION_LENGTH 个字符")
        }
        request.description?.let {
            description = normalizeNullableText(
                it,
                MAX_DESCRIPTION_LENGTH,
                "项目详细介绍不能超过 $MAX_DESCRIPTION_LENGTH 个字符",
            )
        }
        request.status?.let { status = it }
        request.leader?.let {
            leader = normalizeNullableText(it, MAX_LEADER_LENGTH, "项目负责人不能超过 $MAX_LEADER_LENGTH 个字符")
        }
        request.needMembers?.let { needMembers = cleanNeedMembers(it).toMutableList() }
        request.tags?.let { tags = cleanTags(it).toMutableList() }
        request.leaderMcId?.let {
            leaderMcId = normalizeNullableText(it, MAX_LEADER_MC_ID_LENGTH, "负责人 Minecraft ID 不能超过 $MAX_LEADER_MC_ID_LENGTH 个字符")
        }
        request.contactInformation?.let {
            contactInformation = normalizeNullableText(it, MAX_CONTACT_INFORMATION_LENGTH, "联系方式不能超过 $MAX_CONTACT_INFORMATION_LENGTH 个字符")
        }
        request.coverImageUrl?.let {
            coverImageUrl = normalizeNullableText(
                it,
                MAX_COVER_IMAGE_URL_LENGTH,
                "Project cover image URL must not exceed $MAX_COVER_IMAGE_URL_LENGTH characters.",
            )
        }
        request.progress?.let { progress = normalizeProgress(it) }
        request.controlPassword?.let {
            controlPassword = passwordEncoder.encode(ProjectControlPasswordPolicy.normalizeAndValidate(it))
        }
    }

    private fun findObjectItem(id: Int): ObjectItem {
        return objectItemRepository.findById(requirePositiveId(id))
            .orElseThrow { ResourceNotFoundException("项目条目不存在") }
    }

    private fun requirePositiveId(id: Int): Int {
        if (id <= 0) {
            throw ParamErrorException("项目条目 ID 必须大于 0")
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

    private fun normalizeProgress(value: Int?): Int {
        val normalized = value ?: 0
        if (normalized !in 0..100) {
            throw ParamErrorException("Project progress must be between 0 and 100.")
        }
        return normalized
    }

    private fun cleanNeedMembers(items: List<NeedMemberItemRequest>?): List<NeedMemberItem> {
        val normalizedItems = items.orEmpty()
        if (normalizedItems.size > MAX_NEED_MEMBER_SIZE) {
            throw ParamErrorException("项目招募需求不能超过 $MAX_NEED_MEMBER_SIZE 条")
        }

        return normalizedItems.map { item ->
            val number = item.number
            if (number != null && number < 0) {
                throw ParamErrorException("项目招募人数不能小于 0")
            }

            NeedMemberItem().also {
                it.skill = requireText(
                    item.skill,
                    "项目招募技能不能为空",
                    MAX_NEED_MEMBER_SKILL_LENGTH,
                    "项目招募技能不能超过 $MAX_NEED_MEMBER_SKILL_LENGTH 个字符",
                )
                it.number = number
                it.context = normalizeNullableText(
                    item.context,
                    MAX_NEED_MEMBER_CONTEXT_LENGTH,
                    "项目招募说明不能超过 $MAX_NEED_MEMBER_CONTEXT_LENGTH 个字符",
                )
            }
        }
    }

    private fun cleanTags(tags: List<String>?): List<String> {
        return tags.orEmpty()
            .mapNotNull { normalizeNullableText(it, MAX_TAG_LENGTH, "项目标签不能超过 $MAX_TAG_LENGTH 个字符") }
            .distinctBy { it.lowercase(Locale.ROOT) }
    }

    private fun ObjectItem.toResponse(): ObjectItemResponse {
        return ObjectItemResponse(
            id = id,
            title = title,
            type = type,
            introduction = introduction,
            description = description,
            status = status,
            leader = leader,
            needMembers = needMembers.orEmpty().map { it.toResponse() },
            tags = tags.orEmpty().toList(),
            leaderMcId = leaderMcId,
            contactInformation = contactInformation,
            coverImageUrl = coverImageUrl,
            progress = progress,
            hasControlPassword = !controlPassword.isNullOrBlank(),
        )
    }

    private fun NeedMemberItem.toResponse(): NeedMemberItemResponse {
        return NeedMemberItemResponse(
            skill = skill,
            number = number,
            context = context,
        )
    }

    private companion object {
        private const val MAX_BATCH_SIZE = 100
        private const val MAX_TITLE_LENGTH = 128
        private const val MAX_TYPE_LENGTH = 64
        private const val MAX_INTRODUCTION_LENGTH = 255

        /** 项目详细介绍上限（防超长文本无限入库）。 */
        private const val MAX_DESCRIPTION_LENGTH = 50000

        private const val MAX_LEADER_LENGTH = 64
        private const val MAX_NEED_MEMBER_SIZE = 100
        private const val MAX_NEED_MEMBER_SKILL_LENGTH = 64
        private const val MAX_NEED_MEMBER_CONTEXT_LENGTH = 255
        private const val MAX_LEADER_MC_ID_LENGTH = 64
        private const val MAX_CONTACT_INFORMATION_LENGTH = 255
        private const val MAX_COVER_IMAGE_URL_LENGTH = 1024
        private const val MAX_TAG_LENGTH = 32
        private const val MAX_PAGE_SIZE = 100

        /**
         * 对普通用户 / 匿名访客公开的项目状态集合。
         *
         * PENDING / REJECTED / DELETED 属于审核中或已删除的非公开状态，仅管理员可见。
         */
        private val PUBLIC_STATUSES: Set<ObjectItemStatus> = setOf(
            ObjectItemStatus.APPROVED,
            ObjectItemStatus.PREPARING,
            ObjectItemStatus.RECRUITING,
            ObjectItemStatus.IN_PROGRESS,
            ObjectItemStatus.PAUSED,
        )
    }
}
