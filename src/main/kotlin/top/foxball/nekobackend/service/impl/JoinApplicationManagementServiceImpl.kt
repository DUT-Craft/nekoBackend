package top.foxball.nekobackend.service.impl

import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplication
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationRepository
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationStatus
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
    private val joinApplicationRepository: JoinApplicationRepository,
) : JoinApplicationManagementService {

    @Transactional(readOnly = true)
    override fun list(
        objectItemId: Int,
        status: JoinApplicationStatus?,
        request: ObjectItemManageVerifyRequest,
    ): List<JoinApplicationResponse> {
        verifyProject(objectItemId, request)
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

    @Transactional
    override fun accept(
        objectItemId: Int,
        applicationId: Int,
        request: ObjectItemManageVerifyRequest,
    ): JoinApplicationResponse {
        verifyProject(objectItemId, request)
        val application = loadApplication(applicationId, objectItemId)
        application.status = JoinApplicationStatus.ACCEPTED
        return joinApplicationRepository.save(application).toResponse()
    }

    @Transactional
    override fun reject(
        objectItemId: Int,
        applicationId: Int,
        request: JoinApplicationRejectRequest,
    ): JoinApplicationResponse {
        verifyProject(objectItemId, ObjectItemManageVerifyRequest(request.controlPassword))
        val application = loadApplication(applicationId, objectItemId)
        application.status = JoinApplicationStatus.REJECTED
        application.rejectReason = normalizeRejectReason(request.rejectReason)
        return joinApplicationRepository.save(application).toResponse()
    }

    /** 规范化拒绝理由：去空白，空字符串记为 null；校验最大长度。 */
    private fun normalizeRejectReason(rejectReason: String?): String? {
        val normalized = rejectReason?.trim()?.ifBlank { null }
        if (normalized != null && normalized.length > MAX_REJECT_REASON_LENGTH) {
            throw ParamErrorException("拒绝理由不能超过 $MAX_REJECT_REASON_LENGTH 个字符")
        }
        return normalized
    }

    /** 核对项目控制密码，密码错误或不匹配由 ObjectItemManagementService 抛出相应异常。 */
    private fun verifyProject(objectItemId: Int, request: ObjectItemManageVerifyRequest) {
        objectItemManagementService.verify(objectItemId, request)
    }

    /**
     * 加载加入申请并校验其属于指定项目。
     *
     * 申请不存在或不属于该项目均抛出 [ResourceNotFoundException]，
     * 避免向已通过项目密码校验的调用者泄露其他项目申请的存在性。
     */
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
