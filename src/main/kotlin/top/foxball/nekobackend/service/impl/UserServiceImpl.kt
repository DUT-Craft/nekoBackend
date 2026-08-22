package top.foxball.nekobackend.service.impl

import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import top.foxball.nekobackend.datasource.jdbc.Status
import top.foxball.nekobackend.datasource.jdbc.User
import top.foxball.nekobackend.datasource.jdbc.UserRepository
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.handlder.UserAlreadyExistsException
import top.foxball.nekobackend.service.UserService
import java.time.LocalDateTime

@Service
class UserServiceImpl(
    private val userRepository: UserRepository,
    private val passwordEncoder: PasswordEncoder,
) : UserService {

    override fun findByUsername(username: String): User? {
        return userRepository.findByUsername(username)
    }

    override fun findByEmail(email: String): User? {
        return userRepository.findByEmail(email)
    }

    override fun save(user: User): User {
        return userRepository.save(user)
    }

    override fun findById(id: Long): User? {
        return userRepository.findById(id).orElse(null)
    }

    @Transactional
    override fun createUser(username: String, password: String, email: String): User {
        val normalizedUsername = username.trim()
        val normalizedEmail = email.trim()

        if (userRepository.findByUsername(normalizedUsername) != null) {
            throw UserAlreadyExistsException("用户名已存在")
        }
        if (userRepository.findByEmail(normalizedEmail) != null) {
            throw UserAlreadyExistsException("邮箱已存在")
        }

        return userRepository.save(
            User(
                username = validateUsername(normalizedUsername),
                password = passwordEncoder.encode(validatePassword(password))
                    ?: throw IllegalStateException("Password encoding failed."),
                email = normalizedEmail,
                nickname = normalizedUsername,
                registerTime = LocalDateTime.now(),
                status = Status.ACTIVE,
                signature = "This is a signature.",
                avatar = "https://cdn.jsdelivr.net/gh/sakuranoki/cdn/img/avatar/default.png",
            )
        )
    }

    companion object {
        /** 用户名长度区间。 */
        const val USERNAME_MIN_LENGTH = 3
        const val USERNAME_MAX_LENGTH = 30

        /** 密码下限为字符数，上限为 BCrypt 的真实 UTF-8 字节数。 */
        const val PASSWORD_MIN_LENGTH = 8
        const val PASSWORD_MAX_LENGTH = 72

        private val USERNAME_PATTERN = Regex("^[A-Za-z0-9_-]+$")

        fun validatePasswordValue(password: String, fieldLabel: String = "密码"): String {
            if (password.length < PASSWORD_MIN_LENGTH || password.toByteArray(Charsets.UTF_8).size > PASSWORD_MAX_LENGTH) {
                throw ParamErrorException(
                    "$fieldLabel 至少 $PASSWORD_MIN_LENGTH 个字符，且 UTF-8 编码后不能超过 $PASSWORD_MAX_LENGTH 字节"
                )
            }
            return password
        }
    }

    /** 注册用户名规则：3-30 位，仅字母 / 数字 / 下划线 / 连字符，防注入与存储滥用。 */
    fun validateUsername(username: String): String {
        if (username.length !in USERNAME_MIN_LENGTH..USERNAME_MAX_LENGTH) {
            throw ParamErrorException("用户名长度需在 $USERNAME_MIN_LENGTH-$USERNAME_MAX_LENGTH 位之间")
        }
        if (!USERNAME_PATTERN.matches(username)) {
            throw ParamErrorException("用户名仅支持字母、数字、下划线和连字符")
        }
        return username
    }

    /** 密码规则：至少 8 个字符，UTF-8 编码后不超过 72 字节（BCrypt 的真实输入上限）。 */
    fun validatePassword(password: String): String = validatePasswordValue(password)
}
