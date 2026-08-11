package top.foxball.nekobackend.service.project

import org.springframework.web.multipart.MultipartFile
import top.foxball.nekobackend.handlder.ParamErrorException
import java.util.Locale

object ProjectImagePolicy {
    private val allowedExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")

    fun validate(file: MultipartFile) {
        if (file.isEmpty) {
            throw ParamErrorException("Image file must not be empty.")
        }

        val filename = file.originalFilename
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            .orEmpty()
        val extension = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in allowedExtensions) {
            throw ParamErrorException("Unsupported image file type.")
        }

        val contentType = file.contentType?.trim()?.lowercase(Locale.ROOT)
        if (!contentType.isNullOrBlank() && !contentType.startsWith("image/")) {
            throw ParamErrorException("Uploaded file must be an image.")
        }
    }
}
