package top.foxball.nekobackend.service.impl

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplication
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationRepository
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationStatus
import top.foxball.nekobackend.datasource.jdbc.project.NeedMemberItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.ResourceNotFoundException
import top.foxball.nekobackend.service.project.JoinApplicationResponse
import top.foxball.nekobackend.service.project.JoinApplicationSaveRequest
import top.foxball.nekobackend.service.project.JoinApplicationService
import top.foxball.nekobackend.service.project.SubmissionTrackingTokenService

@Service
class JoinApplicationServiceImpl(
    private val objectItemRepository: ObjectItemRepository,
    private val joinApplicationRepository: JoinApplicationRepository,
    private val submissionTrackingTokenService: SubmissionTrackingTokenService,
) : JoinApplicationService {

    @Transactional
    override fun create(objectItemId: Int, request: JoinApplicationSaveRequest): JoinApplicationResponse {
        val resolvedItemId = requirePositiveItemId(objectItemId)
        val objectItem = loadRecruitingObjectItem(resolvedItemId)
        val requestedSkill = requireText(
            request.skill.orEmpty(),
            "申请岗位不能为空",
            MAX_SKILL_LENGTH,
            "申请岗位不能超过 $MAX_SKILL_LENGTH 个字符",
        )
        val recruitmentNeed = findRecruitmentNeed(objectItem, requestedSkill)

        val entity = JoinApplication().also {
            it.objectItemId = resolvedItemId
            it.nickName = requireText(
                request.nickName,
                "申请人昵称不能为空",
                MAX_NICK_NAME_LENGTH,
                "申请人昵称不能超过 $MAX_NICK_NAME_LENGTH 个字符",
            )
            it.mcId = requireText(
                request.mcId,
                "申请人 Minecraft ID 不能为空",
                MAX_MC_ID_LENGTH,
                "申请人 Minecraft ID 不能超过 $MAX_MC_ID_LENGTH 个字符",
            )
            it.contact = requireText(
                request.contact,
                "申请人联系方式不能为空",
                MAX_CONTACT_LENGTH,
                "申请人联系方式不能超过 $MAX_CONTACT_LENGTH 个字符",
            )
            it.reason = requireText(request.reason, "申请理由不能为空")
            it.skill = requireNotNull(recruitmentNeed.skill).trim()
            it.status = JoinApplicationStatus.PENDING
        }
        val saved = joinApplicationRepository.save(entity)
        val applicationId = requireNotNull(saved.id) { "Saved join application id is missing." }
        return saved.toResponse(
            submissionTrackingTokenService.createJoinApplicationToken(resolvedItemId, applicationId),
        )
    }

    @Transactional(readOnly = true)
    override fun findTracked(
        objectItemId: Int,
        applicationId: Int,
        trackingToken: String,
    ): JoinApplicationResponse {
        val normalizedItemId = requirePositiveItemId(objectItemId)
        if (applicationId <= 0) {
            throw ParamErrorException("Join application id must be greater than 0.")
        }
        submissionTrackingTokenService.verifyJoinApplicationToken(normalizedItemId, applicationId, trackingToken)
        val application = joinApplicationRepository.findById(applicationId)
            .orElseThrow { ResourceNotFoundException("Join application does not exist") }
        if (application.objectItemId != normalizedItemId) {
            throw ResourceNotFoundException("Join application does not exist")
        }
        return application.toResponse()
    }

    private fun loadRecruitingObjectItem(objectItemId: Int): ObjectItem {
        return objectItemRepository.findById(objectItemId)
            .orElseThrow { ResourceNotFoundException("Project does not exist") }
            .also { item ->
                if (item.status != ObjectItemStatus.RECRUITING) {
                    throw ResourceNotFoundException("Project does not exist")
                }
            }
    }

    private fun findRecruitmentNeed(objectItem: ObjectItem, requestedSkill: String): NeedMemberItem {
        return objectItem.needMembers.orEmpty().firstOrNull { need ->
            need.number?.let { it > 0 } == true &&
                need.skill?.trim()?.equals(requestedSkill, ignoreCase = true) == true
        } ?: throw ParamErrorException("申请岗位不存在或已关闭")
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

    private fun JoinApplication.toResponse(trackingToken: String? = null): JoinApplicationResponse {
        return JoinApplicationResponse(
            id = id,
            objectItemId = objectItemId,
            nickName = nickName,
            mcId = mcId,
            contact = contact,
            reason = reason,
            skill = skill,
            status = status,
            rejectReason = rejectReason,
            createTime = createTime,
            updateTime = updateTime,
            trackingToken = trackingToken,
        )
    }

    private companion object {
        private const val MAX_NICK_NAME_LENGTH = 64
        private const val MAX_MC_ID_LENGTH = 64
        private const val MAX_CONTACT_LENGTH = 255
        private const val MAX_SKILL_LENGTH = 64
    }
}
