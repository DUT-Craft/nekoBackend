package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service

/**
 * 项目加入申请管理服务，基于项目控制密码对加入申请进行审核。
 *
 * 每个方法都会先通过 [ObjectItemManagementService.verify] 核对项目 ID + 项目控制密码，
 * 校验失败抛出 [top.foxball.nekobackend.handlder.ForbiddenException]；
 * 申请不存在或不属于该项目抛出 [top.foxball.nekobackend.handlder.ResourceNotFoundException]。
 */
@Service
interface JoinApplicationManagementService {
    /** 校验项目控制密码后通过指定的加入申请（置为 ACCEPTED）。 */
    fun accept(
        objectItemId: Int,
        applicationId: Int,
        request: ObjectItemManageVerifyRequest,
    ): JoinApplicationResponse

    /** 校验项目控制密码后拒绝指定的加入申请（置为 REJECTED）。 */
    fun reject(
        objectItemId: Int,
        applicationId: Int,
        request: ObjectItemManageVerifyRequest,
    ): JoinApplicationResponse
}
