package top.foxball.nekobackend.config

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.config.http.SessionCreationPolicy
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter
import top.foxball.nekobackend.security.RestAccessDeniedHandler
import top.foxball.nekobackend.security.RestAuthenticationEntryPoint
import top.foxball.nekobackend.security.jwt.JwtAuthenticationFilter
import top.foxball.nekobackend.security.ratelimit.RateLimitFilter

/**
 * Spring Security 安全配置。
 *
 * 这里负责把 JWT 过滤器、认证失败响应和授权失败响应接入过滤器链。
 */
@Configuration
@EnableMethodSecurity
class SecurityConfig(
    private val jwtAuthenticationFilter: JwtAuthenticationFilter,
    private val rateLimitFilter: RateLimitFilter,
    private val restAuthenticationEntryPoint: RestAuthenticationEntryPoint,
    private val restAccessDeniedHandler: RestAccessDeniedHandler,
) {

    /**
     * 构建无状态安全过滤器链。
     *
     * 登录、注册、注册验证码、公开投稿 / 查询以及项目管理接口放行，其余接口默认要求认证。
     * 项目管理接口（/api/admin/project/object-items 前缀）使用项目控制密码鉴权而非 JWT，
     * 每次请求都由 [top.foxball.nekobackend.service.project.ObjectItemManagementService] 核对密码。
     */
    @Bean
    fun securityFilterChain(http: HttpSecurity): SecurityFilterChain {
        return http
            .csrf { it.disable() }
            .cors { }
            .sessionManagement { it.sessionCreationPolicy(SessionCreationPolicy.STATELESS) }
            .formLogin { it.disable() }
            .httpBasic { it.disable() }
            .logout { it.disable() }
            .exceptionHandling {
                it.authenticationEntryPoint(restAuthenticationEntryPoint)
                    .accessDeniedHandler(restAccessDeniedHandler)
            }
            .authorizeHttpRequests { auth ->
                auth
                    .requestMatchers(
                        "/api/auth/login",
                        "/api/auth/register",
                        "/api/auth/email-code/register",
                        "/api/auth/verification-code",
                        "/api/auth/reset-password",
                        "/api/auth/refresh",
                        "/api/project/**",
                        "/api/public/**",
                        // 项目管理接口使用项目控制密码鉴权（每次请求都需核对），不走 JWT 认证。
                        "/api/admin/project/object-items/**",
                    ).permitAll()
                    .requestMatchers("/file/**").permitAll()
                    .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                    .anyRequest().authenticated()
            }
            // 先注册 JWT 过滤器（锚定在 Spring Security 内置过滤器上），
            // 再把限流过滤器放在它之前：限流必须在鉴权之前生效，才能拦截刷量请求。
            .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter::class.java)
            .addFilterBefore(rateLimitFilter, JwtAuthenticationFilter::class.java)
            .build()
    }
}
