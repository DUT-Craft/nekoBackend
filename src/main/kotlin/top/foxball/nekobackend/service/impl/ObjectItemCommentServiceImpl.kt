package top.foxball.nekobackend.service.impl

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemComment
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.ResourceNotFoundException
import top.foxball.nekobackend.security.SecurityContexts
import top.foxball.nekobackend.service.project.ObjectItemCommentResponse
import top.foxball.nekobackend.service.project.ObjectItemCommentSaveRequest
import top.foxball.nekobackend.service.project.ObjectItemCommentService

@Service
class ObjectItemCommentServiceImpl(
    private val objectItemRepository: ObjectItemRepository,
    private val objectItemCommentRepository: ObjectItemCommentRepository,
) : ObjectItemCommentService {

    @Transactional(readOnly = true)
    override fun findByObjectItem(objectItemId: Int, status: ObjectItemCommentStatus?): List<ObjectItemCommentResponse> {
        val resolvedItemId = requirePositiveItemId(objectItemId)
        val effectiveStatus = if (SecurityContexts.isAdmin()) {
            status ?: ObjectItemCommentStatus.APPROVED
        } else {
            ObjectItemCommentStatus.APPROVED
        }
        loadVisibleObjectItem(resolvedItemId)

        return objectItemCommentRepository.findByObjectItemIdAndStatus(resolvedItemId, effectiveStatus)
            .asSequence()
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    @Transactional(readOnly = true)
    override fun findApproved(): List<ObjectItemCommentResponse> {
        return objectItemCommentRepository.findByStatus(ObjectItemCommentStatus.APPROVED)
            .asSequence()
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    @Transactional
    override fun create(objectItemId: Int, request: ObjectItemCommentSaveRequest): ObjectItemCommentResponse {
        val resolvedItemId = requirePositiveItemId(objectItemId)
        loadVisibleObjectItem(resolvedItemId)

        val entity = ObjectItemComment().also {
            it.objectItemId = resolvedItemId
            it.nickName = requireText(
                request.nickName,
                "评论者昵称不能为空",
                MAX_NICK_NAME_LENGTH,
                "评论者昵称不能超过 $MAX_NICK_NAME_LENGTH 个字符",
            )
            it.content = requireText(
                request.content,
                "评论内容不能为空",
                MAX_CONTENT_LENGTH,
                "评论内容不能超过 $MAX_CONTENT_LENGTH 个字符",
            )
            // 公开投稿接口（/api/project/** 全量 permitAll）不允许客户端自选状态，
            // 强制进入待审核，审核通过后才会在公开列表展示。
            it.status = ObjectItemCommentStatus.PENDING
        }
        return objectItemCommentRepository.save(entity).toResponse()
    }

    private fun loadVisibleObjectItem(objectItemId: Int) {
        val item = objectItemRepository.findById(objectItemId)
            .orElseThrow { ResourceNotFoundException("Project does not exist") }
        if (!SecurityContexts.isAdmin() && item.status !in PUBLIC_STATUSES) {
            throw ResourceNotFoundException("Project does not exist")
        }
    }

    private fun requirePositiveItemId(objectItemId: Int): Int {
        if (objectItemId <= 0) {
            throw ParamErrorException("项目条目 ID 必须大于 0")
        }
        return objectItemId
    }

    private fun requireText(value: String, blankMessage: String): String {
        val normalized = value.trim()
        if (normalized.isBlank()) {
            throw ParamErrorException(blankMessage)
        }
        return normalized
    }

    private fun requireText(value: String, blankMessage: String, maxLength: Int, tooLongMessage: String): String {
        val normalized = requireText(value, blankMessage)
        if (normalized.length > maxLength) {
            throw ParamErrorException(tooLongMessage)
        }
        return normalized
    }

    private fun ObjectItemComment.toResponse(): ObjectItemCommentResponse {
        return ObjectItemCommentResponse(
            id = id,
            objectItemId = objectItemId,
            nickName = nickName,
            content = content,
            status = status,
            createTime = createTime,
            updateTime = updateTime,
        )
    }

    private companion object {
        private const val MAX_NICK_NAME_LENGTH = 64

        /** 单条评论内容上限（防超长文本入库拖慢列表与滥用存储）。 */
        private const val MAX_CONTENT_LENGTH = 2000

        private val PUBLIC_STATUSES = setOf(
            ObjectItemStatus.APPROVED,
            ObjectItemStatus.PREPARING,
            ObjectItemStatus.RECRUITING,
            ObjectItemStatus.IN_PROGRESS,
            ObjectItemStatus.PAUSED,
        )
    }
}
