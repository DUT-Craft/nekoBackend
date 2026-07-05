package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*
import top.foxball.nekobackend.service.project.*
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder

/**
 * 项目管理接口，基于项目控制密码对项目进行身份校验后的管理操作。
 *
 * 与 /api/project 前缀下的公开投稿 / 查询接口不同，本控制器面向项目发起者自身的管理场景：
 * 每次请求都需要传入 项目 ID + 项目控制密码 进行合法性校验，校验失败返回 403。
 * 路径前缀 /api/admin/project/object-items 已在 SecurityConfig 中放行——
 * 这些接口使用项目密码鉴权而非 JWT，因此不需要管理员登录态。
 */
@RestController
@RequestMapping("/api/admin/project/object-items")
class AdminObjectController(
    private val objectItemManagementService: ObjectItemManagementService,
    private val joinApplicationManagementService: JoinApplicationManagementService,
    private val builder: ResponseBuilder,
) {

    /** 传入项目 ID 与控制密码，校验通过后返回项目详情。 */
    @PostMapping("/{id}/verify")
    fun verify(
        @PathVariable id: Int,
        @RequestBody request: ObjectItemManageVerifyRequest,
    ): ResponseEntity<Response> {
        val item = objectItemManagementService.verify(id, request)
        return builder.ok().data(item).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后修改项目信息。 */
    @PutMapping("/{id}")
    fun update(
        @PathVariable id: Int,
        @RequestBody request: ObjectItemManageUpdateRequest,
    ): ResponseEntity<Response> {
        val item = objectItemManagementService.update(id, request)
        return builder.ok().data(item).build()
    }

    /** 传入项目 ID 与当前控制密码，校验通过后替换为新控制密码。 */
    @PatchMapping("/{id}/password")
    fun changePassword(
        @PathVariable id: Int,
        @RequestBody request: ObjectItemPasswordChangeRequest,
    ): ResponseEntity<Response> {
        val item = objectItemManagementService.changePassword(id, request)
        return builder.ok().data(item).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后将项目标记为已删除（软删除）。 */
    @DeleteMapping("/{id}")
    fun delete(
        @PathVariable id: Int,
        @RequestBody request: ObjectItemManageVerifyRequest,
    ): ResponseEntity<Response> {
        val item = objectItemManagementService.delete(id, request)
        return builder.ok().data(item).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后同意指定的加入申请。 */
    @PostMapping("/{id}/join-applications/{applicationId}/accept")
    fun acceptJoinApplication(
        @PathVariable id: Int,
        @PathVariable applicationId: Int,
        @RequestBody request: ObjectItemManageVerifyRequest,
    ): ResponseEntity<Response> {
        val application = joinApplicationManagementService.accept(id, applicationId, request)
        return builder.ok().data(application).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后拒绝指定的加入申请。 */
    @PostMapping("/{id}/join-applications/{applicationId}/reject")
    fun rejectJoinApplication(
        @PathVariable id: Int,
        @PathVariable applicationId: Int,
        @RequestBody request: ObjectItemManageVerifyRequest,
    ): ResponseEntity<Response> {
        val application = joinApplicationManagementService.reject(id, applicationId, request)
        return builder.ok().data(application).build()
    }
}
