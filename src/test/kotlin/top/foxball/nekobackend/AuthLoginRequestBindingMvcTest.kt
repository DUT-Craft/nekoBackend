package top.foxball.nekobackend

import org.junit.jupiter.api.Test
import org.mockito.BDDMockito.given
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest
import org.springframework.context.annotation.Import
import org.springframework.http.MediaType
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import top.foxball.nekobackend.config.CustomWebMvcConfigurer
import top.foxball.nekobackend.config.FastJsonWebMvcConfiguration
import top.foxball.nekobackend.controller.AuthController
import top.foxball.nekobackend.security.RestAccessDeniedHandler
import top.foxball.nekobackend.security.RestAuthenticationEntryPoint
import top.foxball.nekobackend.security.jwt.JwtAuthenticationFilter
import top.foxball.nekobackend.security.ratelimit.RateLimitFilter
import top.foxball.nekobackend.service.AuthService
import top.foxball.nekobackend.service.LoginRequest
import top.foxball.nekobackend.service.LoginResponse
import top.foxball.nekobackend.service.LoginUserResponse
import top.foxball.nekobackend.shared.ResponseBuilder

@WebMvcTest(AuthController::class)
@AutoConfigureMockMvc(addFilters = false)
@Import(ResponseBuilder::class, FastJsonWebMvcConfiguration::class, CustomWebMvcConfigurer::class)
class AuthLoginRequestBindingMvcTest(
    @Autowired private val mockMvc: MockMvc,
) {

    @MockitoBean
    private lateinit var authService: AuthService

    @MockitoBean
    private lateinit var jwtAuthenticationFilter: JwtAuthenticationFilter

    @MockitoBean
    private lateinit var rateLimitFilter: RateLimitFilter

    @MockitoBean
    private lateinit var restAuthenticationEntryPoint: RestAuthenticationEntryPoint

    @MockitoBean
    private lateinit var restAccessDeniedHandler: RestAccessDeniedHandler

    @Test
    fun `login endpoint passes JSON credentials to the authentication service`() {
        val credentials = LoginRequest(username = "admin", password = "1234567890")
        given(authService.login(credentials, "MVC binding test")).willReturn(loginResponse())

        mockMvc.perform(
            post("/api/auth/login")
                .header("User-Agent", "MVC binding test")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""{"username":"admin","password":"1234567890"}"""),
        ).andExpect(status().isOk)

    }

    private fun loginResponse(): LoginResponse {
        return LoginResponse(
            tokenType = "Bearer",
            accessToken = "test-access-token",
            expiresIn = 7200,
            user = LoginUserResponse(
                id = 1,
                username = "admin",
                email = "admin@example.com",
                nickname = "admin",
                identity = null,
                avatar = null,
                signature = null,
                studentId = null,
                grade = null,
                className = null,
                major = null,
                phone = null,
                qqNumber = null,
                isStudentId = false,
                isGrouping = null,
                isClassName = false,
                isMajor = false,
                isPhone = false,
                isQQNumber = false,
                contactInformation = emptyList(),
                tags = emptyList(),
                authorities = listOf("ROLE_ADMIN"),
            ),
        )
    }
}
