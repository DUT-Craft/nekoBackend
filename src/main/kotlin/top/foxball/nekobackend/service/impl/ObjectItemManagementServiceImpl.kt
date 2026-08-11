package top.foxball.nekobackend.service.impl

import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItem
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemRepository
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemStatus
import top.foxball.nekobackend.handlder.ForbiddenException
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.ResourceNotFoundException
import top.foxball.nekobackend.service.project.NeedMemberItemResponse
import top.foxball.nekobackend.service.project.ObjectItemManageUpdateRequest
import top.foxball.nekobackend.service.project.ObjectItemManageVerifyRequest
import top.foxball.nekobackend.service.project.ObjectItemManagementService
import top.foxball.nekobackend.service.project.ObjectItemPasswordChangeRequest
import top.foxball.nekobackend.service.project.ProjectControlPasswordPolicy
import top.foxball.nekobackend.service.project.ObjectItemResponse
import top.foxball.nekobackend.service.project.ObjectItemService
import top.foxball.nekobackend.service.project.ObjectItemUpdateRequest

@Service
class ObjectItemManagementServiceImpl(
    private val objectItemRepository: ObjectItemRepository,
    private val objectItemService: ObjectItemService,
    private val passwordEncoder: PasswordEncoder,
) : ObjectItemManagementService {

    @Transactional(readOnly = true)
    override fun verify(id: Int, request: ObjectItemManageVerifyRequest): ObjectItemResponse {
        return loadAndVerify(id, request.controlPassword).toResponse()
    }

    @Transactional
    override fun update(id: Int, request: ObjectItemManageUpdateRequest): ObjectItemResponse {
        loadAndVerify(id, request.controlPassword)
        // 校验通过后复用 ObjectItemService 的统一字段校验与更新逻辑。
        // 不传递 controlPassword——修改密码请使用 changePassword 接口。
        return objectItemService.update(
            id,
            ObjectItemUpdateRequest(
                id = id,
                title = request.title,
                type = request.type,
                introduction = request.introduction,
                description = request.description,
                status = request.status,
                leader = request.leader,
                needMembers = request.needMembers,
                tags = request.tags,
                leaderMcId = request.leaderMcId,
                contactInformation = request.contactInformation,
                coverImageUrl = request.coverImageUrl,
                progress = request.progress,
            ),
        )
    }

    @Transactional
    override fun changePassword(id: Int, request: ObjectItemPasswordChangeRequest): ObjectItemResponse {
        val item = loadAndVerify(id, request.controlPassword)
        // 新密码不能为空：项目控制密码是当前唯一的管理凭证，清空将导致项目无法再被管理。
        // 直接落库 BCrypt 散列值，不走 ObjectItemService（其内部仅保存明文）。
        item.controlPassword = passwordEncoder.encode(
            ProjectControlPasswordPolicy.normalizeAndValidate(requireNewPassword(request.newControlPassword)),
        )
        return objectItemRepository.save(item).toResponse()
    }

    @Transactional
    override fun delete(id: Int, request: ObjectItemManageVerifyRequest): ObjectItemResponse {
        loadAndVerify(id, request.controlPassword)
        return objectItemService.update(
            id,
            ObjectItemUpdateRequest(id = id, status = ObjectItemStatus.DELETED),
        )
    }

    /**
     * 加载项目并核对控制密码。
     *
     * 项目不存在抛出 [ResourceNotFoundException]；密码为空或不匹配抛出 [ForbiddenException]。
     */
    private fun loadAndVerify(id: Int, controlPassword: String?): ObjectItem {
        val positiveId = requirePositiveId(id)
        val item = objectItemRepository.findById(positiveId)
            .orElseThrow { ResourceNotFoundException("项目条目不存在") }
        if (!matchesPassword(controlPassword, item.controlPassword)) {
            throw ForbiddenException("项目控制密码错误")
        }
        return item
    }

    /**
     * 核对原始密码与存储值是否匹配。
     *
     * 已迁移到 BCrypt 的密码走 [PasswordEncoder.matches]；
     * 兼容历史明文密码（如模拟数据）采用常量时间比较，避免引入计时侧信道。
     */
    private fun matchesPassword(rawPassword: String?, storedPassword: String?): Boolean {
        if (rawPassword.isNullOrBlank() || storedPassword.isNullOrBlank()) {
            return false
        }
        if (storedPassword.startsWith(BCRYPT_PREFIX)) {
            return passwordEncoder.matches(rawPassword, storedPassword)
        }
        return constantTimeEquals(rawPassword, storedPassword)
    }

    /** 校验新密码非空且不超过最大长度，返回规范化后的明文。 */
    private fun requireNewPassword(newPassword: String?): String {
        val normalized = newPassword?.trim().orEmpty()
        if (normalized.isBlank()) {
            throw ParamErrorException("新控制密码不能为空")
        }
        if (normalized.length > MAX_CONTROL_PASSWORD_LENGTH) {
            throw ParamErrorException("项目控制密码不能超过 $MAX_CONTROL_PASSWORD_LENGTH 个字符")
        }
        return normalized
    }

    private fun requirePositiveId(id: Int): Int {
        if (id <= 0) {
            throw ParamErrorException("项目条目 ID 必须大于 0")
        }
        return id
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) {
            return false
        }
        var result = 0
        for (i in a.indices) {
            result = result or (a[i].code xor b[i].code)
        }
        return result == 0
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
            needMembers = needMembers.orEmpty().map {
                NeedMemberItemResponse(
                    skill = it.skill,
                    number = it.number,
                    context = it.context,
                )
            },
            tags = tags.orEmpty().toList(),
            leaderMcId = leaderMcId,
            contactInformation = contactInformation,
            coverImageUrl = coverImageUrl,
            progress = progress,
            hasControlPassword = !controlPassword.isNullOrBlank(),
        )
    }

    private companion object {
        /** BCrypt 散列值前缀（$2a / $2b / $2y 等），用于区分加密存储与历史明文。 */
        private const val BCRYPT_PREFIX = "\$2"
        private const val MAX_CONTROL_PASSWORD_LENGTH = 255
    }
}
