package top.foxball.nekobackend.service.impl

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemComment
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentStatus
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.ResourceNotFoundException
import top.foxball.nekobackend.service.project.ObjectItemCommentManageStatusRequest
import top.foxball.nekobackend.service.project.ObjectItemCommentManagementService
import top.foxball.nekobackend.service.project.ObjectItemCommentResponse
import top.foxball.nekobackend.service.project.ObjectItemManageVerifyRequest
import top.foxball.nekobackend.service.project.ObjectItemManagementService

@Service
class ObjectItemCommentManagementServiceImpl(
    private val objectItemManagementService: ObjectItemManagementService,
    private val objectItemCommentRepository: ObjectItemCommentRepository,
) : ObjectItemCommentManagementService {

    @Transactional(readOnly = true)
    override fun list(
        objectItemId: Int,
        status: ObjectItemCommentStatus?,
        request: ObjectItemManageVerifyRequest,
    ): List<ObjectItemCommentResponse> {
        verifyProject(objectItemId, request)
        val comments = if (status != null) {
            objectItemCommentRepository.findByObjectItemIdAndStatus(objectItemId, status)
        } else {
            objectItemCommentRepository.findByObjectItemId(objectItemId)
        }
        return comments.asSequence()
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    @Transactional
    override fun review(
        objectItemId: Int,
        commentId: Int,
        request: ObjectItemCommentManageStatusRequest,
    ): ObjectItemCommentResponse {
        verifyProject(objectItemId, request.toVerifyRequest())
        val comment = loadComment(commentId, objectItemId)
        comment.status = request.status
        return objectItemCommentRepository.save(comment).toResponse()
    }

    @Transactional
    override fun reviewByAdmin(
        objectItemId: Int,
        commentId: Int,
        status: ObjectItemCommentStatus,
    ): ObjectItemCommentResponse {
        // 管理员无需项目控制密码，直接加载评论并改状态。
        val comment = loadComment(commentId, objectItemId)
        comment.status = status
        return objectItemCommentRepository.save(comment).toResponse()
    }

    @Transactional
    override fun delete(
        objectItemId: Int,
        commentId: Int,
        request: ObjectItemManageVerifyRequest,
    ) {
        verifyProject(objectItemId, request)
        val comment = loadComment(commentId, objectItemId)
        comment.status = ObjectItemCommentStatus.DELETED
        objectItemCommentRepository.save(comment)
    }

    /** 核对项目控制密码，密码错误或不匹配由 ObjectItemManagementService 抛出相应异常。 */
    private fun verifyProject(objectItemId: Int, request: ObjectItemManageVerifyRequest) {
        objectItemManagementService.verify(objectItemId, request)
    }

    /**
     * 加载项目评论并校验其属于指定项目。
     *
     * 评论不存在或不属于该项目均抛出 [ResourceNotFoundException]，
     * 避免向已通过项目密码校验的调用者泄露其他项目评论的存在性。
     */
    private fun loadComment(commentId: Int, objectItemId: Int): ObjectItemComment {
        if (commentId <= 0) {
            throw ParamErrorException("项目评论 ID 必须大于 0")
        }
        val comment = objectItemCommentRepository.findById(commentId)
            .orElseThrow { ResourceNotFoundException("项目评论不存在") }
        if (comment.objectItemId != objectItemId) {
            throw ResourceNotFoundException("项目评论不存在")
        }
        return comment
    }

    private fun ObjectItemCommentManageStatusRequest.toVerifyRequest() =
        ObjectItemManageVerifyRequest(controlPassword = controlPassword)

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
}
