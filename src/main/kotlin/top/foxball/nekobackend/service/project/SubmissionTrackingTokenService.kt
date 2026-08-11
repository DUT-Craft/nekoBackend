package top.foxball.nekobackend.service.project

import org.springframework.stereotype.Service
import top.foxball.nekobackend.handlder.TokenInvalidException
import top.foxball.nekobackend.security.jwt.JwtProperties
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/** Signs anonymous submission identifiers without storing another secret in the database. */
@Service
class SubmissionTrackingTokenService(
    private val jwtProperties: JwtProperties,
) {
    private val encoder = Base64.getUrlEncoder().withoutPadding()
    private val decoder = Base64.getUrlDecoder()

    fun createIdeaToken(mindId: Int): String = create("idea", mindId.toString())

    fun verifyIdeaToken(mindId: Int, token: String) {
        verify("idea", mindId.toString(), token)
    }

    fun createJoinApplicationToken(objectItemId: Int, applicationId: Int): String =
        create("join", "$objectItemId:$applicationId")

    fun verifyJoinApplicationToken(objectItemId: Int, applicationId: Int, token: String) {
        verify("join", "$objectItemId:$applicationId", token)
    }

    private fun create(kind: String, subject: String): String {
        val payload = encoder.encodeToString("$kind:$subject".toByteArray(StandardCharsets.UTF_8))
        return "$payload.${sign(payload)}"
    }

    private fun verify(kind: String, subject: String, rawToken: String) {
        val parts = rawToken.trim().split(".", limit = 2)
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            throw TokenInvalidException("Submission tracking token is invalid.")
        }

        val expectedSignature = sign(parts[0])
        if (!MessageDigest.isEqual(
                expectedSignature.toByteArray(StandardCharsets.UTF_8),
                parts[1].toByteArray(StandardCharsets.UTF_8),
            )
        ) {
            throw TokenInvalidException("Submission tracking token is invalid.")
        }

        val payload = try {
            String(decoder.decode(parts[0]), StandardCharsets.UTF_8)
        } catch (_: IllegalArgumentException) {
            throw TokenInvalidException("Submission tracking token is invalid.")
        }
        if (payload != "$kind:$subject") {
            throw TokenInvalidException("Submission tracking token is invalid.")
        }
    }

    private fun sign(value: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(jwtProperties.secret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        return encoder.encodeToString(mac.doFinal(value.toByteArray(StandardCharsets.UTF_8)))
    }
}
