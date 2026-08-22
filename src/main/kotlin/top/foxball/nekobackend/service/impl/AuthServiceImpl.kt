package top.foxball.nekobackend.service.impl

import org.slf4j.LoggerFactory
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import top.foxball.nekobackend.config.EmailVerificationProperties
import top.foxball.nekobackend.datasource.jdbc.Status
import top.foxball.nekobackend.handlder.*
import top.foxball.nekobackend.security.AuthPrincipal
import top.foxball.nekobackend.security.NekoUserDetailsService
import top.foxball.nekobackend.security.jwt.JwtProperties
import top.foxball.nekobackend.security.jwt.JwtSessionService
import top.foxball.nekobackend.security.jwt.JwtTokenService
import top.foxball.nekobackend.service.*

@Service
class AuthServiceImpl(
    private val userDetailsService: NekoUserDetailsService,
    private val userService: UserService,
    private val passwordEncoder: PasswordEncoder,
    private val jwtTokenService: JwtTokenService,
    private val jwtSessionService: JwtSessionService,
    private val jwtProperties: JwtProperties,
    private val emailVerificationService: EmailVerificationService,
    private val inviteCodeService: InviteCodeService,
    private val emailVerificationProperties: EmailVerificationProperties,
    private val stringRedisTemplate: StringRedisTemplate,
) : AuthService {

    private val log = LoggerFactory.getLogger(AuthServiceImpl::class.java)

    override fun sendRegisterEmailCode(
        request: SendRegisterEmailCodeRequest,
        userAgent: String,
    ): SendEmailVerificationCodeResponse {
        val username = request.username.trim()
        val email = request.email.trim()

        if (username.isBlank() || email.isBlank()) {
            throw ParamErrorException("用户名和邮箱不能为空")
        }
        if (userService.findByUsername(username) != null) {
            throw UserAlreadyExistsException("用户名已存在")
        }
        if (userService.findByEmail(email) != null) {
            throw UserAlreadyExistsException("邮箱已存在")
        }

        return emailVerificationService.sendCode(
            username = username,
            email = email,
            purpose = EmailVerificationPurpose.REGISTER,
            userAgent = userAgent,
        )
    }

    override fun sendResetPasswordEmailCode(
        request: SendResetPasswordEmailCodeRequest,
        userAgent: String,
    ): SendEmailVerificationCodeResponse {
        val email = request.email.trim()
        if (email.isBlank()) {
            throw ParamErrorException("邮箱不能为空")
        }
        val user = userService.findByEmail(email)
        // 防枚举：邮箱未注册或账号被禁用时，与成功场景返回完全一致的响应，
        // 不向调用方泄露“该邮箱是否存在绑定账号”。
        if (user == null || user.status != Status.ACTIVE) {
            return resetPasswordPlaceholderResponse()
        }

        return try {
            emailVerificationService.sendCode(
                username = user.username,
                email = email,
                purpose = EmailVerificationPurpose.CHANGE_PASSWORD,
                userAgent = userAgent,
            )
        } catch (_: ParamErrorException) {
            // 限流等可预期失败也返回统一结果，避免通过 HTTP 状态区分邮箱是否注册。
            resetPasswordPlaceholderResponse()
        } catch (_: EmailSendFailedException) {
            // 邮件发送失败同样不暴露账号存在性；服务端日志保留实际原因。
            resetPasswordPlaceholderResponse()
        }
    }

    @Transactional
    override fun resetPassword(
        request: ResetPasswordRequest,
        userAgent: String,
    ): ChangePasswordResponse {
        val email = request.email.trim()
        if (email.isBlank() || request.emailCode.isBlank() || request.newPassword.isBlank()) {
            throw ParamErrorException("邮箱、验证码和新密码不能为空")
        }
        // 与注册一致的密码规则（至少 8 字符、UTF-8 编码后不超过 BCrypt 的 72 字节上限）。
        UserServiceImpl.validatePasswordValue(request.newPassword, "新密码")
        // 防枚举：缺失/禁用账号与“验证码错误”使用相同响应，避免 reset-password
        // 被直接用 404/400 差异探测邮箱是否注册。
        val user = userService.findByEmail(email)
        if (user == null || user.status != Status.ACTIVE) {
            throw VerificationCodeInvalidException()
        }

        emailVerificationService.verifyCode(
            username = user.username,
            email = email,
            code = request.emailCode,
            purpose = EmailVerificationPurpose.CHANGE_PASSWORD,
            userAgent = userAgent,
            consumeOnSuccess = false,
        )

        user.password = passwordEncoder.encode(request.newPassword)
            ?: throw IllegalStateException("Password encoding failed.")
        userService.save(user)
        user.id?.let { jwtSessionService.revokeAll(it) }
        deleteChangePasswordEmailCodeAfterCommit(user.username, email)

        return ChangePasswordResponse(changed = true)
    }

    override fun refresh(rawToken: String, userAgent: String): RefreshTokenResponse {
        val token = rawToken.removePrefix("Bearer ").trim()
        if (token.isBlank()) {
            throw TokenInvalidException("Token 不能为空")
        }
        val claims = jwtTokenService.parseWithoutExpiration(token)
        // 安全修复：旧 token 必须仍在会话白名单内才允许刷新。
        // 已登出（revoke）、改密吊销（revokeAll）或超出刷新窗口（条目自然过期）的 token 一律拒绝，
        // 防止任何历史 token 无限换新；同时校验 User-Agent 与登录时一致。
        jwtSessionService.validate(
            token = token,
            userId = claims.userId,
            userAgent = userAgent,
        )
        val user = userService.findById(claims.userId) ?: throw TokenInvalidException("用户不存在")
        if (user.status != Status.ACTIVE) {
            throw UserDisabledException()
        }

        // 签发新 Token 并保存会话
        val authorities = user.roles.mapNotNull { it.name }
        val newAccessToken = jwtTokenService.createAccessToken(
            userId = claims.userId,
            username = user.username,
            authorities = authorities,
        )
        // 原子消费旧 Token：并发携带同一 Token 刷新时只有一方成功，
        // 另一方（重放/被盗 Token）立即失效，防止同一 Token 无限轮换出多个新会话。
        if (!jwtSessionService.consume(token, claims.userId)) {
            throw TokenInvalidException("Token 已被使用或撤销，请重新登录")
        }
        jwtSessionService.save(
            token = newAccessToken,
            userId = claims.userId,
            userAgent = userAgent.trim(),
        )

        return RefreshTokenResponse(
            accessToken = newAccessToken,
            expiresIn = jwtProperties.accessTokenTtlSeconds,
        )
    }

    override fun logout(rawToken: String, userAgent: String) {
        val token = rawToken.removePrefix("Bearer ").trim()
        if (token.isBlank()) return
        try {
            val claims = jwtTokenService.parseWithoutExpiration(token)
            jwtSessionService.revoke(token, claims.userId)
        } catch (ex: TokenInvalidException) {
            // Token 已过期或被撤销，无需再注销。
        } catch (ex: Exception) {
            // Redis 故障等意外失败不能装作注销成功，记录日志便于排查"退出后仍在线"的反馈。
            log.warn("Logout failed unexpectedly.", ex)
        }
    }

    @Transactional
    override fun register(request: RegisterRequest, userAgent: String): RegisterResponse {
        val username = request.username.trim()
        val email = request.email.trim()

        if (
            username.isBlank() ||
            request.password.isBlank() ||
            email.isBlank() ||
            request.verificationCode.isBlank() ||
            request.inviteCode.isBlank()
        ) {
            throw ParamErrorException("用户名、密码、邮箱、验证码和邀请码不能为空")
        }

        emailVerificationService.verifyCode(
            username = username,
            email = email,
            code = request.verificationCode,
            purpose = EmailVerificationPurpose.REGISTER,
            userAgent = userAgent,
            consumeOnSuccess = false,
        )
        val inviteCode = inviteCodeService.validateForRegister(request.inviteCode, email, userAgent)

        val user = userService.createUser(
            username = username,
            password = request.password,
            email = email,
        )
        inviteCodeService.consumeForRegister(
            inviteCode = inviteCode,
            user = user,
            email = email,
            userAgent = userAgent,
        )
        deleteRegisterEmailCodeAfterCommit(username, email)

        return user.toRegisterResponse()
    }

    override fun sendChangePasswordEmailCode(
        userId: Long,
        userAgent: String,
    ): SendEmailVerificationCodeResponse {
        val user = userService.findById(userId) ?: throw UserNotFoundException()
        if (user.status != Status.ACTIVE) {
            throw UserDisabledException()
        }

        return emailVerificationService.sendCode(
            username = user.username,
            email = user.email,
            purpose = EmailVerificationPurpose.CHANGE_PASSWORD,
            userAgent = userAgent,
        )
    }

    @Transactional
    override fun changePassword(
        userId: Long,
        request: ChangePasswordRequest,
        userAgent: String,
    ): ChangePasswordResponse {
        if (
            request.oldPassword.isBlank() ||
            request.newPassword.isBlank() ||
            request.verificationCode.isBlank()
        ) {
            throw ParamErrorException("旧密码、新密码和验证码不能为空")
        }
        // 与注册一致的密码规则（至少 8 字符、UTF-8 编码后不超过 BCrypt 的 72 字节上限）。
        UserServiceImpl.validatePasswordValue(request.newPassword, "新密码")

        val user = userService.findById(userId) ?: throw UserNotFoundException()
        if (user.status != Status.ACTIVE) {
            throw UserDisabledException()
        }

        if (!passwordEncoder.matches(request.oldPassword, user.password)) {
            throw UsernameOrPasswordErrorException("旧密码错误")
        }

        emailVerificationService.verifyCode(
            username = user.username,
            email = user.email,
            code = request.verificationCode,
            purpose = EmailVerificationPurpose.CHANGE_PASSWORD,
            userAgent = userAgent,
            consumeOnSuccess = false,
        )

        user.password = passwordEncoder.encode(request.newPassword)
            ?: throw IllegalStateException("Password encoding failed.")
        userService.save(user)
        jwtSessionService.revokeAll(userId)
        deleteChangePasswordEmailCodeAfterCommit(user.username, user.email)

        return ChangePasswordResponse(changed = true)
    }

    override fun login(request: LoginRequest, userAgent: String): LoginResponse {
        if (request.username.isBlank() || request.password.isBlank()) {
            throw UsernameOrPasswordErrorException()
        }
        if (userAgent.isBlank()) {
            throw ParamErrorException("User-Agent 不能为空")
        }

        val normalizedUsername = request.username.trim()
        // 账号级防爆破：连续失败达到阈值后临时锁定，成功登录即清零。
        ensureLoginAllowed(normalizedUsername)

        val principal = try {
            userDetailsService.loadUserByUsername(normalizedUsername) as AuthPrincipal
        } catch (ex: UsernameNotFoundException) {
            recordLoginFailure(normalizedUsername)
            throw UsernameOrPasswordErrorException()
        }

        if (!passwordEncoder.matches(request.password, principal.password)) {
            recordLoginFailure(normalizedUsername)
            throw UsernameOrPasswordErrorException()
        }

        if (!principal.isEnabled) {
            throw UserDisabledException()
        }

        clearLoginFailures(normalizedUsername)

        val authorities = principal.authorities.mapNotNull { it.authority }
        val user = userService.findById(principal.userId) ?: throw UserNotFoundException()
        val accessToken = jwtTokenService.createAccessToken(
            userId = principal.userId,
            username = principal.username,
            authorities = authorities,
        )
        jwtSessionService.save(
            token = accessToken,
            userId = principal.userId,
            userAgent = userAgent.trim(),
        )

        return LoginResponse(
            tokenType = "Bearer",
            accessToken = accessToken,
            expiresIn = jwtProperties.accessTokenTtlSeconds,
            user = LoginUserResponse(
                id = user.id ?: principal.userId,
                username = user.username,
                email = user.email,
                nickname = user.nickname,
                identity = user.identity,
                avatar = user.avatar,
                signature = user.signature,
                studentId = user.studentId,
                grade = user.grade,
                className = user.className,
                major = user.major,
                phone = user.phone,
                qqNumber = user.qqNumber,
                isStudentId = user.isStudentId,
                isGrouping = user.isGrouping,
                isClassName = user.isClassName,
                isMajor = user.isMajor,
                isPhone = user.isPhone,
                isQQNumber = user.isQQNumber,
                contactInformation = user.contactInformation ?: emptyList(),
                tags = user.tags.toTagResponses(),
                authorities = authorities,
            ),
        )
    }

    override fun currentUser(userId: Long): CurrentUserResponse {
        return userService.findById(userId)?.toCurrentUserResponse() ?: throw UserNotFoundException()
    }

    // ===================== 账号级登录防爆破 =====================

    /** 连续失败达到该次数后临时锁定账号。 */
    private val maxLoginFailures = 5

    /** 失败计数窗口（同时是锁定时长）：首次失败后 5 分钟内计满 5 次即锁定至窗口结束。 */
    private val loginFailureWindow = java.time.Duration.ofMinutes(5)

    /** 防枚举场景下返回的占位有效期（秒），与真实验证码 TTL 同源，避免响应字段值泄露邮箱是否注册。 */
    private val resetPasswordPlaceholderTtlSeconds =
        emailVerificationProperties.ttlSeconds.takeIf { it > 0 } ?: 600L

    private fun resetPasswordPlaceholderResponse() = SendEmailVerificationCodeResponse(
        sent = true,
        expiresInSeconds = resetPasswordPlaceholderTtlSeconds,
    )

    private fun loginFailKey(username: String): String = "auth:login:fail:$username"

    private fun ensureLoginAllowed(username: String) {
        val failures = stringRedisTemplate.opsForValue().get(loginFailKey(username))?.toIntOrNull() ?: 0
        if (failures >= maxLoginFailures) {
            throw UsernameOrPasswordErrorException("登录失败次数过多，请约 ${loginFailureWindow.toMinutes()} 分钟后再试")
        }
    }

    private fun recordLoginFailure(username: String) {
        val key = loginFailKey(username)
        val failures = stringRedisTemplate.opsForValue().increment(key) ?: return
        // 每次失败都无条件刷新 TTL：即使某次 expire 未执行（异常/进程中断），
        // 计数也不会演变成无过期的永久键把账号锁死到人工清理为止。
        stringRedisTemplate.expire(key, loginFailureWindow)
    }

    private fun clearLoginFailures(username: String) {
        stringRedisTemplate.delete(loginFailKey(username))
    }

    private fun top.foxball.nekobackend.datasource.jdbc.User.toRegisterResponse(): RegisterResponse {
        return RegisterResponse(
            id = id ?: throw IllegalStateException("Created user id is missing."),
            username = username,
            email = email,
            nickname = nickname,
            identity = identity,
            avatar = avatar,
            signature = signature,
            studentId = studentId,
            grade = grade,
            className = className,
            major = major,
            phone = phone,
            qqNumber = qqNumber,
            isStudentId = isStudentId,
            isGrouping = isGrouping,
            isClassName = isClassName,
            isMajor = isMajor,
            isPhone = isPhone,
            isQQNumber = isQQNumber,
            contactInformation = contactInformation ?: emptyList(),
        )
    }

    private fun deleteRegisterEmailCodeAfterCommit(username: String, email: String) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            emailVerificationService.deleteCode(
                username = username,
                email = email,
                purpose = EmailVerificationPurpose.REGISTER,
            )
            return
        }

        TransactionSynchronizationManager.registerSynchronization(
            object : TransactionSynchronization {
                override fun afterCommit() {
                    emailVerificationService.deleteCode(
                        username = username,
                        email = email,
                        purpose = EmailVerificationPurpose.REGISTER,
                    )
                }
            }
        )
    }

    private fun deleteChangePasswordEmailCodeAfterCommit(username: String, email: String) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            emailVerificationService.deleteCode(
                username = username,
                email = email,
                purpose = EmailVerificationPurpose.CHANGE_PASSWORD,
            )
            return
        }

        TransactionSynchronizationManager.registerSynchronization(
            object : TransactionSynchronization {
                override fun afterCommit() {
                    emailVerificationService.deleteCode(
                        username = username,
                        email = email,
                        purpose = EmailVerificationPurpose.CHANGE_PASSWORD,
                    )
                }
            }
        )
    }

    private fun top.foxball.nekobackend.datasource.jdbc.User.toCurrentUserResponse(): CurrentUserResponse {
        return CurrentUserResponse(
            id = id ?: throw IllegalStateException("User id is missing."),
            username = username,
            email = email,
            nickname = nickname,
            identity = identity,
            avatar = avatar,
            signature = signature,
            studentId = studentId,
            grade = grade,
            className = className,
            major = major,
            phone = phone,
            qqNumber = qqNumber,
            isStudentId = isStudentId,
            isGrouping = isGrouping,
            isClassName = isClassName,
            isMajor = isMajor,
            isPhone = isPhone,
            isQQNumber = isQQNumber,
            contactInformation = contactInformation ?: emptyList(),
            tags = tags.toTagResponses(),
        )
    }
}
