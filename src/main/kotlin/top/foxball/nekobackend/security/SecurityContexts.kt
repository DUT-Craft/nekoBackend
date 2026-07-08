package top.foxball.nekobackend.security

import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder

/**
 * 安全上下文工具：在 Service 层判定当前请求主体的身份特征。
 *
 * 即使路由配置为 [org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer.AuthorizationManagerRequestMatcherRegistry.permitAll]，
 * [top.foxball.nekobackend.security.jwt.JwtAuthenticationFilter] 仍会先于授权执行：
 * 携带合法管理员 JWT 的请求会写入非匿名 [Authentication]；匿名请求则是 [AnonymousAuthenticationToken]。
 * 因此在公开查询接口内部，可据此区分「管理员视角」与「普通用户 / 匿名视角」。
 */
object SecurityContexts {

    /** 管理员权限标识（与 [top.foxball.nekobackend.security.permission.GroupAuthorizationService] 统一加 ROLE_ 前缀）。 */
    private const val ADMIN_AUTHORITY = "ROLE_ADMIN"

    /**
     * 当前请求是否由已认证的管理员发起。
     *
     * 匿名、未认证或非管理员主体均返回 false；仅当 principal 已认证且持有 [ADMIN_AUTHORITY] 时返回 true。
     */
    fun isAdmin(): Boolean {
        val authentication = SecurityContextHolder.getContext().authentication ?: return false
        return isAuthenticated(authentication) &&
            authentication.authorities.any { it.authority == ADMIN_AUTHORITY }
    }

    private fun isAuthenticated(authentication: Authentication): Boolean {
        return authentication.isAuthenticated &&
            authentication !is AnonymousAuthenticationToken
    }
}
