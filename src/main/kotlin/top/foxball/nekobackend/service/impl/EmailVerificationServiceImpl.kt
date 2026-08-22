package top.foxball.nekobackend.service.impl

import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.StringRedisTemplate
import org.springframework.mail.MailException
import org.springframework.mail.SimpleMailMessage
import org.springframework.mail.javamail.JavaMailSender
import org.springframework.stereotype.Service
import top.foxball.nekobackend.config.EmailVerificationProperties
import top.foxball.nekobackend.datasource.redis.EmailCode
import top.foxball.nekobackend.datasource.redis.EmailCodeRepository
import top.foxball.nekobackend.handlder.EmailSendFailedException
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.VerificationCodeInvalidException
import top.foxball.nekobackend.service.EmailVerificationPurpose
import top.foxball.nekobackend.service.EmailVerificationService
import top.foxball.nekobackend.service.SendEmailVerificationCodeResponse
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Duration
import java.util.regex.Pattern

@Service
class EmailVerificationServiceImpl(
    private val mailSender: JavaMailSender,
    private val emailCodeRepository: EmailCodeRepository,
    private val stringRedisTemplate: StringRedisTemplate,
    private val properties: EmailVerificationProperties,
) : EmailVerificationService {

    private val log = LoggerFactory.getLogger(EmailVerificationServiceImpl::class.java)
    private val secureRandom = SecureRandom()

    override fun sendCode(
        username: String,
        email: String,
        purpose: EmailVerificationPurpose,
        userAgent: String,
    ): SendEmailVerificationCodeResponse {
        val normalizedUsername = normalizeUsername(username)
        val normalizedEmail = normalizeEmail(email)
        val normalizedUserAgent = normalizeUserAgent(userAgent)

        // 安全加固：按邮箱限制发送频率（同一邮箱 60 秒内只能发送 1 次）
        val throttleKey = "auth:email_code:throttle:${sha256(normalizedEmail)}"
        val canSend = stringRedisTemplate.opsForValue().setIfAbsent(throttleKey, "1", Duration.ofSeconds(60))
        if (canSend == false) {
            throw ParamErrorException("验证码发送过于频繁，请 60 秒后再试")
        }

        // 安全加固：同一邮箱每小时最多发送 MAX_EMAILS_PER_HOUR 封验证码，防邮件轰炸。
        val hourlyKey = "auth:email_code:hourly:${sha256(normalizedEmail)}"
        val sentThisHour = stringRedisTemplate.opsForValue().increment(hourlyKey) ?: 1L
        if (sentThisHour == 1L) {
            stringRedisTemplate.expire(hourlyKey, Duration.ofHours(1))
        }
        if (sentThisHour > MAX_EMAILS_PER_HOUR) {
            // 配额超限不算一次真实发送：回滚 60 秒节流键，避免占着节流额度却发不出邮件。
            stringRedisTemplate.delete(throttleKey)
            throw ParamErrorException("该邮箱本小时验证码发送次数已达上限，请 1 小时后再试")
        }

        val ttlSeconds = properties.ttlSeconds.takeIf { it > 0 } ?: DEFAULT_TTL_SECONDS
        val code = generateCode()
        val key = redisKey(purpose, normalizedUsername, normalizedEmail)
        val record = EmailCode().apply {
            this.id = key
            this.code = code
            this.email = normalizedEmail
            this.userName = normalizedUsername
            this.userAgent = normalizedUserAgent
            this.ttlSeconds = ttlSeconds
        }

        emailCodeRepository.save(record)
        try {
            mailSender.send(buildMessage(normalizedEmail, code, purpose, ttlSeconds))
        } catch (ex: MailException) {
            emailCodeRepository.deleteById(key)
            stringRedisTemplate.delete(throttleKey)
            // 发送失败回滚小时配额，避免白白占用额度。
            stringRedisTemplate.opsForValue().decrement(hourlyKey)
            log.warn(
                "Failed to send email verification code. purpose={}, username={}, email={}",
                purpose.redisValue,
                normalizedUsername,
                maskEmail(normalizedEmail),
                ex,
            )
            throw EmailSendFailedException()
        }

        return SendEmailVerificationCodeResponse(
            sent = true,
            expiresInSeconds = ttlSeconds,
        )
    }

    override fun verifyCode(
        username: String,
        email: String,
        code: String,
        purpose: EmailVerificationPurpose,
        userAgent: String,
        consumeOnSuccess: Boolean,
    ) {
        val normalizedUsername = normalizeUsername(username)
        val normalizedEmail = normalizeEmail(email)
        val normalizedCode = code.trim()
        val normalizedUserAgent = normalizeUserAgent(userAgent)
        if (normalizedCode.isBlank()) {
            throw VerificationCodeInvalidException()
        }

        val key = redisKey(purpose, normalizedUsername, normalizedEmail)
        val record = emailCodeRepository.findById(key).orElseThrow { VerificationCodeInvalidException() }

        if (
            record.userName != normalizedUsername ||
            record.email != normalizedEmail ||
            record.code != normalizedCode ||
            record.userAgent != normalizedUserAgent
        ) {
            // 防暴力猜码：同一验证码校验失败次数达上限后直接作废该验证码。
            val failKey = "auth:email_code:fail:$key"
            val failures = stringRedisTemplate.opsForValue().increment(failKey) ?: 1L
            if (failures == 1L) {
                stringRedisTemplate.expire(failKey, Duration.ofSeconds(record.ttlSeconds.coerceAtLeast(60L)))
            }
            if (failures >= MAX_VERIFY_ATTEMPTS) {
                emailCodeRepository.deleteById(key)
                stringRedisTemplate.delete(failKey)
            }
            throw VerificationCodeInvalidException()
        }

        // 校验成功即清除失败计数（无论是否消费验证码）。
        stringRedisTemplate.delete("auth:email_code:fail:$key")

        if (consumeOnSuccess) {
            emailCodeRepository.deleteById(key)
        }
    }

    override fun deleteCode(
        username: String,
        email: String,
        purpose: EmailVerificationPurpose,
    ) {
        val normalizedUsername = normalizeUsername(username)
        val normalizedEmail = normalizeEmail(email)
        emailCodeRepository.deleteById(redisKey(purpose, normalizedUsername, normalizedEmail))
    }

    private fun buildMessage(
        email: String,
        code: String,
        purpose: EmailVerificationPurpose,
        ttlSeconds: Long,
    ): SimpleMailMessage {
        val message = SimpleMailMessage()
        val from = properties.from.trim()
        if (from.isNotBlank()) {
            message.from = from
        }
        message.setTo(email)
        message.subject = "${properties.subjectPrefix.trim().ifBlank { "NekoBackend" }} ${purpose.mailTitle}"
        message.text = """
            您的${purpose.mailTitle}是：$code

            验证码将在 ${ttlSeconds / 60} 分钟内有效，请勿泄露给他人。
        """.trimIndent()
        return message
    }

    private fun generateCode(): String {
        val length = properties.codeLength.coerceIn(MIN_CODE_LENGTH, MAX_CODE_LENGTH)
        return buildString {
            repeat(length) {
                append(secureRandom.nextInt(10))
            }
        }
    }

    private fun normalizeUsername(username: String): String {
        return username.trim().takeIf { it.isNotBlank() }
            ?: throw ParamErrorException("用户名不能为空")
    }

    private fun normalizeEmail(email: String): String {
        val trimmed = email.trim().takeIf { it.isNotBlank() }
            ?: throw ParamErrorException("邮箱不能为空")
        if (!EMAIL_PATTERN.matcher(trimmed).matches()) {
            throw ParamErrorException("邮箱格式不正确")
        }
        return trimmed
    }

    private fun normalizeUserAgent(userAgent: String?): String {
        return userAgent?.trim()?.takeIf { it.isNotBlank() }
            ?: throw ParamErrorException("User-Agent 不能为空")
    }

    private fun maskEmail(email: String): String {
        val atIndex = email.indexOf('@')
        if (atIndex <= 1) return "***"

        val prefix = email.take(atIndex)
        val domain = email.drop(atIndex)
        return "${prefix.first()}***${prefix.last()}$domain"
    }

    private fun redisKey(
        purpose: EmailVerificationPurpose,
        username: String,
        email: String,
    ): String {
        return "auth:email_code:${purpose.redisValue}:${sha256(username)}:${sha256(email)}"
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val DEFAULT_TTL_SECONDS = 600L
        private const val MIN_CODE_LENGTH = 4
        private const val MAX_CODE_LENGTH = 10
        private val EMAIL_PATTERN = Pattern.compile("^[a-zA-Z0-9_+&*-]+(?:\\.[a-zA-Z0-9_+&*-]+)*@(?:[a-zA-Z0-9-]+\\.)+[a-zA-Z]{2,7}$")

        /** 同一邮箱每小时的验证码发送上限（防邮件轰炸）。 */
        private const val MAX_EMAILS_PER_HOUR = 5L

        /** 同一验证码允许的校验失败次数，超过即作废（防暴力猜码）。 */
        private const val MAX_VERIFY_ATTEMPTS = 5L
    }
}
