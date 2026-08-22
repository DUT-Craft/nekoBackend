package top.foxball.nekobackend.config

import org.springframework.boot.ApplicationArguments
import org.springframework.boot.ApplicationRunner
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import top.foxball.nekobackend.datasource.jdbc.Status
import top.foxball.nekobackend.datasource.jdbc.Role
import top.foxball.nekobackend.datasource.jdbc.RoleRepository
import top.foxball.nekobackend.datasource.jdbc.User
import top.foxball.nekobackend.datasource.jdbc.UserRepository
import java.time.LocalDateTime

/**
 * 应用启动后自动生成用户模拟数据。
 */
@Component
@ConditionalOnProperty(prefix = "neko.demo-data", name = ["enabled"], havingValue = "true")
class MockUserDataInitializer(
    private val userRepository: UserRepository,
    private val roleRepository: RoleRepository,
    private val passwordEncoder: PasswordEncoder,
) : ApplicationRunner {

    override fun run(args: ApplicationArguments) {
        val now = LocalDateTime.now()
        val users = (1..10)
            .map { index -> buildMockUser(index, now) }
            .filter { user ->
                userRepository.findByUsername(user.username) == null &&
                        userRepository.findByEmail(user.email) == null
            }

        if (users.isNotEmpty()) {
            userRepository.saveAll(users)
        }

        val adminRole = roleRepository.findByCode(ADMIN_ROLE_CODE)
            ?: roleRepository.save(Role(code = ADMIN_ROLE_CODE, name = "管理员", description = "本地项目管理演示角色"))
        val existingAdmin = userRepository.findByUsername(ADMIN_USERNAME)
        if (existingAdmin == null && userRepository.findByEmail(ADMIN_EMAIL) == null) {
            val admin = User(
                username = ADMIN_USERNAME,
                password = encodedDefaultPassword(),
                email = ADMIN_EMAIL,
                nickname = ADMIN_USERNAME,
                registerTime = now,
                status = Status.ACTIVE,
                signature = "这是admin模拟用户。",
                avatar = "https://cdn.jsdelivr.net/gh/sakuranoki/cdn/img/avatar/default.png",
                studentId = "2026admin",
                grade = "2026级",
                className = "软件admin班",
                major = "软件工程",
                phone = "138000000admin",
                qqNumber = "100000admin",
                isStudentId = true,
                isGrouping = "mock",
                isClassName = true,
                isMajor = true,
                isPhone = false,
                isQQNumber = false,
                contactInformation = mutableListOf("mock_user_admin@example.com"),
            )
            admin.roles.add(adminRole)
            userRepository.save(admin)
            println("已生成模拟管理用户：$admin")
        } else if (existingAdmin != null) {
            var changed = false
            if (existingAdmin.roles.none { it.code.equals(ADMIN_ROLE_CODE, ignoreCase = true) }) {
                existingAdmin.roles.add(adminRole)
                changed = true
            }
            if (changed) {
                userRepository.save(existingAdmin)
                println("已补回模拟管理用户 ADMIN 角色：${existingAdmin.username}")
            } else {
                println("模拟管理用户已存在，跳过：${existingAdmin.username}")
            }
        } else {
            println("无法生成模拟管理用户：邮箱 $ADMIN_EMAIL 已被其他账号占用")
        }
    }

    private fun buildMockUser(index: Int, now: LocalDateTime): User {
        val suffix = index.toString().padStart(2, '0')

        return User(
            username = "mock_user_$suffix",
            password = passwordEncoder.encode(DEFAULT_PASSWORD)
                ?: throw IllegalStateException("Password encoding failed."),
            email = "mock_user_$suffix@example.com",
            nickname = "模拟用户$suffix",
            registerTime = now.minusDays((10 - index).toLong()),
            status = Status.ACTIVE,
            signature = "这是第 $index 个模拟用户。",
            avatar = "https://cdn.jsdelivr.net/gh/sakuranoki/cdn/img/avatar/default.png",
            studentId = "2026$suffix",
            grade = "2026级",
            className = "软件${suffix}班",
            major = "软件工程",
            phone = "138000000$suffix",
            qqNumber = "100000$suffix",
            isStudentId = index % 2 == 0,
            isGrouping = "mock",
            isClassName = true,
            isMajor = true,
            isPhone = false,
            isQQNumber = false,
            contactInformation = mutableListOf("mock_user_$suffix@example.com"),
        )
    }

    private fun encodedDefaultPassword(): String {
        return passwordEncoder.encode(DEFAULT_PASSWORD)
            ?: throw IllegalStateException("Password encoding failed.")
    }

    private companion object {
        private const val DEFAULT_PASSWORD = "1234567890"
        private const val ADMIN_ROLE_CODE = "ADMIN"
        private const val ADMIN_USERNAME = "admin"
        private const val ADMIN_EMAIL = "admin@example.com"
    }
}
