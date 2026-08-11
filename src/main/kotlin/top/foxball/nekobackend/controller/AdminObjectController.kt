package top.foxball.nekobackend.controller

import org.springframework.http.ResponseEntity
import org.springframework.http.MediaType
import org.springframework.web.bind.annotation.*
import org.springframework.web.multipart.MultipartFile
import top.foxball.nekobackend.datasource.jdbc.project.JoinApplicationStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemCommentStatus
import top.foxball.nekobackend.datasource.jdbc.project.ObjectItemUpdateStatus
import top.foxball.nekobackend.service.project.*
import top.foxball.nekobackend.service.FileStorageService
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder

/**
 * 项目管理接口，基于项目控制密码对项目进行身份校验后的管理操作。
 *
 * 与 /api/project 前缀下的公开投稿 / 查询接口不同，本控制器面向项目发起者自身的管理场景：
 * 每次请求都需要传入 项目 ID + 项目控制密码 进行合法性校验，校验失败返回 403。
 * 路径前缀 /api/admin/project/object-items 已在 SecurityConfig 中放行——
 * 这些接口使用项目密码鉴权而非 JWT，因此不需要管理员登录态。
 *
 * 鉴权凭证传递约定：
 * - GET / DELETE：[controlPassword] 通过 query 参数传递（无请求体）；
 * - POST / PUT / PATCH：[controlPassword] 放在请求体中与其他字段一起传递。
 */
@RestController
@RequestMapping("/api/admin/project/object-items")
class AdminObjectController(
    private val objectItemManagementService: ObjectItemManagementService,
    private val joinApplicationManagementService: JoinApplicationManagementService,
    private val objectItemUpdateManagementService: ObjectItemUpdateManagementService,
    private val objectItemCommentManagementService: ObjectItemCommentManagementService,
    private val fileStorageService: FileStorageService,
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

    @PostMapping("/{id}/images", consumes = [MediaType.MULTIPART_FORM_DATA_VALUE])
    fun uploadImage(
        @PathVariable id: Int,
        @RequestHeader(name = PROJECT_CONTROL_PASSWORD_HEADER, required = false) controlPasswordHeader: String?,
        @RequestParam(required = false) controlPassword: String?,
        @RequestParam("file") file: MultipartFile,
    ): ResponseEntity<Response> {
        ProjectImagePolicy.validate(file)
        objectItemManagementService.verify(id, projectPassword(controlPasswordHeader, controlPassword))
        return builder.ok().data(fileStorageService.upload(null, file)).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后返回该项目的加入申请列表（含 PENDING）。 */
    @GetMapping("/{id}/join-applications")
    fun listJoinApplications(
        @PathVariable id: Int,
        @RequestParam(required = false) status: JoinApplicationStatus?,
        @RequestHeader(name = PROJECT_CONTROL_PASSWORD_HEADER, required = false) controlPasswordHeader: String?,
        @RequestParam(required = false) controlPassword: String?,
    ): ResponseEntity<Response> {
        val applications = joinApplicationManagementService.list(
            id,
            status,
            projectPassword(controlPasswordHeader, controlPassword),
        )
        return builder.ok().data(applications).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后通过指定的加入申请（置为 ACCEPTED）。 */
    @PostMapping("/{id}/join-applications/{applicationId}/accept")
    fun acceptJoinApplication(
        @PathVariable id: Int,
        @PathVariable applicationId: Int,
        @RequestBody request: ObjectItemManageVerifyRequest,
    ): ResponseEntity<Response> {
        val application = joinApplicationManagementService.accept(id, applicationId, request)
        return builder.ok().data(application).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后拒绝指定的加入申请（置为 REJECTED），可附带拒绝理由。 */
    @PostMapping("/{id}/join-applications/{applicationId}/reject")
    fun rejectJoinApplication(
        @PathVariable id: Int,
        @PathVariable applicationId: Int,
        @RequestBody request: JoinApplicationRejectRequest,
    ): ResponseEntity<Response> {
        val application = joinApplicationManagementService.reject(id, applicationId, request)
        return builder.ok().data(application).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后返回该项目的动态列表（含 PENDING）。 */
    @GetMapping("/{id}/updates")
    fun listUpdates(
        @PathVariable id: Int,
        @RequestParam(required = false) status: ObjectItemUpdateStatus?,
        @RequestHeader(name = PROJECT_CONTROL_PASSWORD_HEADER, required = false) controlPasswordHeader: String?,
        @RequestParam(required = false) controlPassword: String?,
    ): ResponseEntity<Response> {
        val updates = objectItemUpdateManagementService.list(
            id,
            status,
            projectPassword(controlPasswordHeader, controlPassword),
        )
        return builder.ok().data(updates).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后发布新的项目动态。 */
    @PostMapping("/{id}/updates")
    fun createUpdate(
        @PathVariable id: Int,
        @RequestBody request: ObjectItemUpdateManageCreateRequest,
    ): ResponseEntity<Response> {
        val update = objectItemUpdateManagementService.create(id, request)
        return builder.ok().data(update).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后修改指定的项目动态，空值字段表示不修改。 */
    @PutMapping("/{id}/updates/{updateId}")
    fun updateUpdate(
        @PathVariable id: Int,
        @PathVariable updateId: Int,
        @RequestBody request: ObjectItemUpdateManageUpdateRequest,
    ): ResponseEntity<Response> {
        val update = objectItemUpdateManagementService.update(id, updateId, request)
        return builder.ok().data(update).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后软删除指定的项目动态（置为 DELETED）。 */
    @DeleteMapping("/{id}/updates/{updateId}")
    fun deleteUpdate(
        @PathVariable id: Int,
        @PathVariable updateId: Int,
        @RequestHeader(name = PROJECT_CONTROL_PASSWORD_HEADER, required = false) controlPasswordHeader: String?,
        @RequestParam(required = false) controlPassword: String?,
    ): ResponseEntity<Response> {
        objectItemUpdateManagementService.delete(
            id,
            updateId,
            projectPassword(controlPasswordHeader, controlPassword),
        )
        return builder.ok().build()
    }

    /** 传入项目 ID 与控制密码，校验通过后返回该项目的评论列表（含 PENDING）。 */
    @GetMapping("/{id}/comments")
    fun listComments(
        @PathVariable id: Int,
        @RequestParam(required = false) status: ObjectItemCommentStatus?,
        @RequestHeader(name = PROJECT_CONTROL_PASSWORD_HEADER, required = false) controlPasswordHeader: String?,
        @RequestParam(required = false) controlPassword: String?,
    ): ResponseEntity<Response> {
        val comments = objectItemCommentManagementService.list(
            id,
            status,
            projectPassword(controlPasswordHeader, controlPassword),
        )
        return builder.ok().data(comments).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后审核指定的项目评论（PENDING → APPROVED/REJECTED/DELETED）。 */
    @PatchMapping("/{id}/comments/{commentId}/status")
    fun reviewComment(
        @PathVariable id: Int,
        @PathVariable commentId: Int,
        @RequestBody request: ObjectItemCommentManageStatusRequest,
    ): ResponseEntity<Response> {
        val comment = objectItemCommentManagementService.review(id, commentId, request)
        return builder.ok().data(comment).build()
    }

    /** 传入项目 ID 与控制密码，校验通过后软删除指定的项目评论（置为 DELETED）。 */
    @DeleteMapping("/{id}/comments/{commentId}")
    fun deleteComment(
        @PathVariable id: Int,
        @PathVariable commentId: Int,
        @RequestHeader(name = PROJECT_CONTROL_PASSWORD_HEADER, required = false) controlPasswordHeader: String?,
        @RequestParam(required = false) controlPassword: String?,
    ): ResponseEntity<Response> {
        objectItemCommentManagementService.delete(
            id,
            commentId,
            projectPassword(controlPasswordHeader, controlPassword),
        )
        return builder.ok().build()
    }

    private fun projectPassword(headerValue: String?, queryValue: String?): ObjectItemManageVerifyRequest {
        val controlPassword = headerValue?.trim()?.takeIf { it.isNotBlank() }
            ?: queryValue?.trim().orEmpty()
        return ObjectItemManageVerifyRequest(controlPassword)
    }

    private companion object {
        const val PROJECT_CONTROL_PASSWORD_HEADER = "X-Project-Control-Password"
    }
}
