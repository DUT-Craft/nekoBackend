package top.foxball.nekobackend.handlder

import jakarta.servlet.http.HttpServletRequest
import org.slf4j.LoggerFactory
import org.springframework.core.annotation.Order
import org.springframework.http.ResponseEntity
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.HttpRequestMethodNotSupportedException
import org.springframework.web.bind.MissingRequestHeaderException
import org.springframework.web.bind.MissingServletRequestParameterException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException
import org.springframework.web.servlet.NoHandlerFoundException
import org.springframework.web.servlet.resource.NoResourceFoundException
import top.foxball.nekobackend.shared.Response
import top.foxball.nekobackend.shared.ResponseBuilder


@Order(2)
@RestControllerAdvice
/**
 * 全局异常处理器。
 *
 * 将 Controller 层抛出的常见异常统一转换为项目标准的 [Response] 响应结构，
 * 避免框架默认异常信息直接暴露给客户端。
 */
class GlobalExceptionHandler {
    private val log = LoggerFactory.getLogger(this.javaClass)
    private val builder = ResponseBuilder()

    /**
     * 处理业务异常，沿用异常中携带的业务状态码与提示信息。
     */
    @ExceptionHandler(BusinessException::class)
    fun onBusinessException(ex: BusinessException): ResponseEntity<Response> {
        return builder.status(ex.status)
            .message(ex.message)
            .build()
    }

    /**
     * 处理方法级鉴权拒绝（如 [@RequireRole] 校验失败抛出的 AuthorizationDeniedException）。
     *
     * 注意：过滤器链上的拒绝由 RestAccessDeniedHandler 处理；此处兜底方法级 AOP 抛出的
     * [AccessDeniedException]（发生在 DispatcherServlet 内，不会回传到过滤器链），
     * 统一返回 403，避免落入兜底 500。
     */
    @ExceptionHandler(AccessDeniedException::class)
    fun onAccessDeniedException(ex: AccessDeniedException): ResponseEntity<Response> {
        val authentication = SecurityContextHolder.getContext().authentication
        if (authentication == null || authentication is AnonymousAuthenticationToken || !authentication.isAuthenticated) {
            return builder.unauthorized()
                .message("Authentication is required")
                .build()
        }

        return builder.forbidden()
            .message(ex.message ?: "禁止访问")
            .build()
    }

    /**
     * 处理请求方法不支持的异常，例如对只支持 GET 的接口发起 POST 请求。
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException::class)
    fun onHttpRequestMethodNotSupportedException(ex: HttpRequestMethodNotSupportedException): ResponseEntity<Response> {
        return builder.badRequest()
            .message("Method \"${ex.method}\" is not supported on this endpoint.")
            .build()
    }

    /**
     * 处理资源或路由不存在的异常，统一返回 404 响应。
     */
    @ExceptionHandler(NoResourceFoundException::class, NoHandlerFoundException::class)
    fun onNoResourceOrHandlerFoundException(): ResponseEntity<Response> {
        return builder.notFound().build()
    }

    /**
     * 处理缺少必填请求参数的异常。
     */
    @ExceptionHandler(MissingServletRequestParameterException::class)
    fun onMissingServletRequestParameterException(ex: MissingServletRequestParameterException): ResponseEntity<Response> {
        return builder.badRequest()
            .message("Required parameter \"${ex.parameterName}\" is not provided!")
            .build()
    }

    /**
     * 处理缺少必填请求头的异常。
     */
    @ExceptionHandler(MissingRequestHeaderException::class)
    fun onMissingRequestHeaderException(ex: MissingRequestHeaderException): ResponseEntity<Response> {
        return builder.badRequest()
            .message("Required request header \"${ex.headerName}\" is not provided!")
            .build()
    }

    /**
     * 处理请求参数类型转换失败的异常。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException::class)
    fun onMethodArgumentTypeMismatchException(ex: MethodArgumentTypeMismatchException): ResponseEntity<Response> {
        return builder.badRequest()
            .message("Parameter \"${ex.parameter.parameterName}\" type mismatch. Expected ${ex.requiredType}.")
            .build()
    }

    /**
     * 处理非法参数异常，并记录警告日志以便排查调用方传参问题。
     */
    @ExceptionHandler(IllegalArgumentException::class)
    fun onIllegalArgumentException(ex: IllegalArgumentException?): ResponseEntity<Response> {
        log.warn("Illegal argument access happened: ", ex)
        val rawMsg = ex?.message
        val safeMsg = if (rawMsg.isNullOrBlank() || rawMsg.contains("Exception") || rawMsg.contains("org.") || rawMsg.contains("java.") || rawMsg.contains("SQL")) {
            "参数非法或格式错误"
        } else {
            rawMsg
        }
        return builder.badRequest()
            .message(safeMsg)
            .build()
    }

    /**
     * 兜底处理未被前面方法捕获的异常，记录错误日志后返回统一的服务器异常响应。
     */
    @ExceptionHandler(Exception::class)
    fun onException(req: HttpServletRequest, ex: Exception?): ResponseEntity<Response> {
        log.error("Got an exception while process request: {}", req.requestURI, ex)
        return builder.exception().build()
    }
}
