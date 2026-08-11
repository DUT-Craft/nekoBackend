package top.foxball.nekobackend.service.impl

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplication
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationRepository
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationStatus
import top.foxball.nekobackend.datasource.jdbc.project.NeedMemberItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemRepository
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.ResourceNotFoundException
import top.foxball.nekobackend.service.project.JoinApplicationManagementService
import top.foxball.nekobackend.service.project.JoinApplicationRejectRequest
import top.foxball.nekobackend.service.project.JoinApplicationResponse
import top.foxball.nekobackend.service.project.ObjectItemManageVerifyRequest
import top.foxball.nekobackend.service.project.ObjectItemManagementService

@Service
class JoinApplicationManagementServiceImpl(
    private val objectItemManagementService: ObjectItemManagementService,
    private val objectItemRepository: ObjectItemRepository,
    private val joinApplicationRepository: JoinApplicationRepository,
) : JoinApplicationManagementService {

    @Transactional(readOnly = true)
    override fun list(
        objectItemId: Int,
        status: JoinApplicationStatus?,
        request: ObjectItemManageVerifyRequest,
    ): List<JoinApplicationResponse> {
        verifyProject(objectItemId, request)
        return listApplications(objectItemId, status)
    }

    @Transactional(readOnly = true)
    override fun listByAdmin(
        objectItemId: Int,
        status: JoinApplicationStatus?,
    ): List<JoinApplicationResponse> {
        ensureObjectItemExists(objectItemId)
        return listApplications(objectItemId, status)
    }

    @Transactional
    override fun accept(
        objectItemId: Int,
        applicationId: Int,
        request: ObjectItemManageVerifyRequest,
    ): JoinApplicationResponse {
        verifyProject(objectItemId, request)
        return acceptApplication(objectItemId, applicationId)
    }

    @Transactional
    override fun acceptByAdmin(objectItemId: Int, applicationId: Int): JoinApplicationResponse {
        return acceptApplication(objectItemId, applicationId)
    }

    @Transactional
    override fun reject(
        objectItemId: Int,
        applicationId: Int,
        request: JoinApplicationRejectRequest,
    ): JoinApplicationResponse {
        verifyProject(objectItemId, ObjectItemManageVerifyRequest(request.controlPassword))
        return rejectApplication(objectItemId, applicationId, request.rejectReason)
    }

    @Transactional
    override fun rejectByAdmin(
        objectItemId: Int,
        applicationId: Int,
        rejectReason: String?,
    ): JoinApplicationResponse {
        ensureObjectItemExists(objectItemId)
        return rejectApplication(objectItemId, applicationId, rejectReason)
    }

    private fun listApplications(
        objectItemId: Int,
        status: JoinApplicationStatus?,
    ): List<JoinApplicationResponse> {
        val applications = if (status != null) {
            joinApplicationRepository.findByObjectItemIdAndStatus(objectItemId, status)
        } else {
            joinApplicationRepository.findByObjectItemId(objectItemId)
        }
        return applications.asSequence()
            .sortedBy { it.id ?: Int.MAX_VALUE }
            .map { it.toResponse() }
            .toList()
    }

    private fun acceptApplication(objectItemId: Int, applicationId: Int): JoinApplicationResponse {
        val objectItem = loadObjectItemForUpdate(objectItemId)
        val application = loadApplication(applicationId, objectItemId)
        requirePending(application)

        val skill = application.skill?.trim()?.takeIf { it.isNotBlank() }
            ?: throw ParamErrorException("申请岗位不存在或已关闭")
        val recruitmentNeed = findRecruitmentNeed(objectItem, skill)
        val capacity = requireNotNull(recruitmentNeed.number)
        val acceptedCount = joinApplicationRepository.countByObjectItemIdAndSkillIgnoreCaseAndStatus(
            objectItemId,
            skill,
            JoinApplicationStatus.ACCEPTED,
        )
        if (acceptedCount >= capacity) {
            throw ParamErrorException("该岗位已满员")
        }

        application.status = JoinApplicationStatus.ACCEPTED
        application.rejectReason = null
        return joinApplicationRepository.save(application).toResponse()
    }

    private fun rejectApplication(
        objectItemId: Int,
        applicationId: Int,
        rejectReason: String?,
    ): JoinApplicationResponse {
        val application = loadApplication(applicationId, objectItemId)
        requirePending(application)
        application.status = JoinApplicationStatus.REJECTED
        application.rejectReason = normalizeRejectReason(rejectReason)
        return joinApplicationRepository.save(application).toResponse()
    }

    private fun findRecruitmentNeed(objectItem: ObjectItem, skill: String): NeedMemberItem {
        return objectItem.needMembers.orEmpty().firstOrNull { need ->
            need.number?.let { it > 0 } == true &&
                need.skill?.trim()?.equals(skill, ignoreCase = true) == true
        } ?: throw ParamErrorException("申请岗位不存在或已关闭")
    }

    private fun requirePending(application: JoinApplication) {
        if (application.status != JoinApplicationStatus.PENDING) {
            throw ParamErrorException("该申请已处理")
        }
    }

    private fun normalizeRejectReason(rejectReason: String?): String? {
        val normalized = rejectReason?.trim()?.ifBlank { null }
        if (normalized != null && normalized.length > MAX_REJECT_REASON_LENGTH) {
            throw ParamErrorException("拒绝理由不能超过 $MAX_REJECT_REASON_LENGTH 个字符")
        }
        return normalized
    }

    private fun verifyProject(objectItemId: Int, request: ObjectItemManageVerifyRequest) {
        objectItemManagementService.verify(objectItemId, request)
    }

    private fun ensureObjectItemExists(objectItemId: Int) {
        if (!objectItemRepository.existsById(requirePositiveObjectItemId(objectItemId))) {
            throw ResourceNotFoundException("项目条目不存在")
        }
    }

    private fun loadObjectItemForUpdate(objectItemId: Int): ObjectItem {
        return objectItemRepository.findByIdForUpdate(requirePositiveObjectItemId(objectItemId))
            ?: throw ResourceNotFoundException("项目条目不存在")
    }

    private fun loadApplication(applicationId: Int, objectItemId: Int): JoinApplication {
        if (applicationId <= 0) {
            throw ParamErrorException("加入申请 ID 必须大于 0")
        }
        val application = joinApplicationRepository.findById(applicationId)
            .orElseThrow { ResourceNotFoundException("加入申请不存在") }
        if (application.objectItemId != objectItemId) {
            throw ResourceNotFoundException("加入申请不存在")
        }
        return application
    }

    private fun requirePositiveObjectItemId(objectItemId: Int): Int {
        if (objectItemId <= 0) {
            throw ParamErrorException("项目条目 ID 必须大于 0")
        }
        return objectItemId
    }

    private fun JoinApplication.toResponse(): JoinApplicationResponse {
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
        )
    }

    private companion object {
        private const val MAX_REJECT_REASON_LENGTH = 255
    }
}
