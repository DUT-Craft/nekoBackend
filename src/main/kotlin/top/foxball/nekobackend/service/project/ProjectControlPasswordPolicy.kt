package top.foxball.nekobackend.service.project

import top.foxball.nekobackend.handlder.ParamErrorException

object ProjectControlPasswordPolicy {
    private const val MIN_LENGTH = 6
    private const val MAX_UTF8_BYTES = 72

    fun normalizeAndValidate(value: String?): String {
        val normalized = value?.trim().orEmpty()
        if (normalized.isBlank()) {
            throw ParamErrorException("Project control password is required")
        }
        if (normalized.length < MIN_LENGTH) {
            throw ParamErrorException("Project control password must be at least $MIN_LENGTH characters")
        }
        if (normalized.toByteArray(Charsets.UTF_8).size > MAX_UTF8_BYTES) {
            throw ParamErrorException("Project control password must not exceed $MAX_UTF8_BYTES UTF-8 bytes")
        }
        return normalized
    }
}
