package top.foxball.nekobackend.service.impl

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.nekobackend.datasource.jdbc.project.Mind
import top.foxball.nekobackend.datasource.jdbc.project.MindRepository
import top.foxball.nekobackend.datasource.jdbc.project.MindStatus
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.ResourceNotFoundException
import top.foxball.nekobackend.service.project.MindQueryRequest
import top.foxball.nekobackend.service.project.MindResponse
import top.foxball.nekobackend.service.project.MindSaveRequest
import top.foxball.nekobackend.service.project.MindService
import top.foxball.nekobackend.service.project.MindUpdateRequest

@Service
class MindServiceImpl(
    private val mindRepository: MindRepository,
) : MindService {

    @Transactional
    override fun save(request: MindSaveRequest): MindResponse {
        return mindRepository.save(request.toEntity()).toResponse()
    }

    @Transactional
    override fun saveBatch(requests: List<MindSaveRequest>): List<MindResponse> {
        validateBatchSize(requests, "批量保存想法不能为空")
        return mindRepository.saveAll(requests.map { it.toEntity() })
            .map { it.toResponse() }
    }

    @Transactional(readOnly = true)
    override fun findById(id: Int): MindResponse {
        return findMind(id).toResponse()
    }

    @Transactional(readOnly = true)
    override fun query(request: MindQueryRequest): List<MindResponse> {
        val ids = normalizeIds(request.ids)
        val normalizedTitle = normalizeNullableText(request.title)
        val normalizedNickName = normalizeNullableText(request.nickName)
        val normalizedMcId = normalizeNullableText(request.mcId)
        val statuses = normalizeStatuses(request.status, request.statuses)

        val source = if (ids.isNullOrEmpty()) {
            mindRepository.findAll()
        } else {
            mindRepository.findAllById(ids).toList()
        }

        return source.asSequence()
            .filter { normalizedTitle == null || it.title?.contains(normalizedTitle, ignoreCase = true) == true }
            .filter { normalizedNickName == null || it.nickName?.contains(normalizedNickName, ignoreCase = true) == true }
            .filter { statuses.isEmpty() || it.status in statuses }
            .filter { normalizedMcId == null || it.mcId?.equals(normalizedMcId, ignoreCase = true) == true }
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    @Transactional(readOnly = true)
    override fun findByStatus(status: MindStatus): List<MindResponse> {
        return mindRepository.findByStatus(status)
            .asSequence()
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    @Transactional(readOnly = true)
    override fun findByStatuses(statuses: List<MindStatus>): List<MindResponse> {
        val normalizedStatuses = normalizeRequiredStatuses(statuses)
        return mindRepository.findByStatusIn(normalizedStatuses)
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
            it.content = normalizeNullableText(content)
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
        request.content?.let { content = normalizeNullableText(it) }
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

    private fun Mind.toResponse(): MindResponse {
        return MindResponse(
            id = id,
            title = title,
            nickName = nickName,
            status = status,
            content = content,
            mcId = mcId,
        )
    }

    private companion object {
        private const val MAX_BATCH_SIZE = 100
        private const val MAX_TITLE_LENGTH = 128
        private const val MAX_NICK_NAME_LENGTH = 64
        private const val MAX_MC_ID_LENGTH = 64
    }
}
