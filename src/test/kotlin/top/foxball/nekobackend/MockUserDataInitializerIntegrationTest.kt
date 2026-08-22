package top.foxball.nekobackend

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertFalse
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.DefaultApplicationArguments
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest
import org.springframework.context.annotation.Import
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.test.context.ActiveProfiles
import top.foxball.nekobackend.config.MockUserDataInitializer
import top.foxball.nekobackend.config.SecurityEncoderConfig
import top.foxball.nekobackend.datasource.jdbc.RoleRepository
import top.foxball.nekobackend.datasource.jdbc.User
import top.foxball.nekobackend.datasource.jdbc.UserRepository
import java.time.LocalDateTime

@DataJpaTest
@ActiveProfiles("test")
@Import(SecurityEncoderConfig::class)
class MockUserDataInitializerIntegrationTest(
    @Autowired private val userRepository: UserRepository,
    @Autowired private val roleRepository: RoleRepository,
    @Autowired private val passwordEncoder: PasswordEncoder,
) {

    @Test
    fun `existing demo admin keeps its password and regains the admin role`() {
        userRepository.save(
            User(
                username = "admin",
                password = requireNotNull(passwordEncoder.encode("outdated-demo-password")),
                email = "admin@example.com",
                registerTime = LocalDateTime.now(),
            ),
        )

        MockUserDataInitializer(userRepository, roleRepository, passwordEncoder)
            .run(DefaultApplicationArguments())

        val admin = requireNotNull(userRepository.findByUsername("admin"))
        assertTrue(passwordEncoder.matches("outdated-demo-password", admin.password))
        assertFalse(passwordEncoder.matches("1234567890", admin.password))
        assertTrue(admin.roles.any { it.code == "ADMIN" })
    }
}
