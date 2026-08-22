package top.foxball.nekobackend.service.project

import org.springframework.web.multipart.MultipartFile
import top.foxball.nekobackend.handlder.ParamErrorException
import java.util.Locale
import javax.imageio.ImageIO
import javax.imageio.stream.ImageInputStream

object ProjectImagePolicy {
    private val allowedExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp")
    private val safeMimeTypes = mapOf(
        "jpg" to setOf("image/jpeg", "image/pjpeg"),
        "jpeg" to setOf("image/jpeg", "image/pjpeg"),
        "png" to setOf("image/png"),
        "gif" to setOf("image/gif"),
        "webp" to setOf("image/webp"),
        "bmp" to setOf("image/bmp", "image/x-ms-bmp"),
    )

    /** 单边最大像素，防止“解压炸弹”在解码阶段分配巨额内存。 */
    private const val MAX_IMAGE_DIMENSION = 8000

    /** 宽 × 高 总像素上限（4000 万像素）。 */
    private const val MAX_TOTAL_PIXELS = 40_000_000L

    fun validate(file: MultipartFile) {
        if (file.isEmpty) {
            throw ParamErrorException("图片文件不能为空")
        }

        val filename = file.originalFilename
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            .orEmpty()
        val extension = filename.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in allowedExtensions) {
            throw ParamErrorException("不支持的图片文件格式：$extension")
        }

        val rawContentType = file.contentType?.trim()?.lowercase(Locale.ROOT)
        if (rawContentType.isNullOrBlank() || !rawContentType.startsWith("image/")) {
            throw ParamErrorException("上传文件必须是合法的图片类型")
        }

        val expectedMimes = safeMimeTypes[extension]
        if (expectedMimes != null && expectedMimes.none { rawContentType.startsWith(it) }) {
            throw ParamErrorException("文件后缀与 MIME 类型不匹配")
        }

        val bytes = file.inputStream.use { input ->
            input.readNBytes(16)
        }
        if (bytes.size < 4) {
            throw ParamErrorException("图片文件数据过短或损坏")
        }

        if (!matchesMagicBytes(extension, bytes)) {
            throw ParamErrorException("图片文件头部魔数校验失败，非真实图片格式")
        }

        // 对可被标准 Java ImageIO 解码的格式进行图片解析校验
        if (extension in setOf("jpg", "jpeg", "png", "gif", "bmp")) {
            // 先读取头部中的宽高做上限校验，避免恶意小文件声明超大尺寸导致解码 OOM。
            assertReasonableDimensions(file)
            try {
                val image = file.inputStream.use { input -> ImageIO.read(input) }
                if (image == null || image.width <= 0 || image.height <= 0) {
                    throw ParamErrorException("图片内容解码失败或尺寸无效")
                }
            } catch (ex: Exception) {
                if (ex is ParamErrorException) throw ex
                throw ParamErrorException("图片内容解码校验异常：${ex.message}")
            }
        }
    }

    /**
     * 在完整解码前，用 ImageReader 只读图片头部的宽高信息做尺寸上限校验。
     * 防止“解压炸弹”（例如声明 100000x100000 的小体积 PNG）触发巨量内存分配。
     */
    private fun assertReasonableDimensions(file: MultipartFile) {
        try {
            ImageIO.createImageInputStream(file.inputStream).use { stream ->
                if (stream == null) {
                    throw ParamErrorException("无法读取图片尺寸")
                }
                val readers = ImageIO.getImageReaders(stream)
                if (!readers.hasNext()) {
                    throw ParamErrorException("不支持的图片编码格式")
                }
                val reader = readers.next()
                try {
                    reader.input = stream
                    val width = reader.getWidth(0)
                    val height = reader.getHeight(0)
                    if (width <= 0 || height <= 0) {
                        throw ParamErrorException("图片尺寸信息无效")
                    }
                    if (width > MAX_IMAGE_DIMENSION || height > MAX_IMAGE_DIMENSION) {
                        throw ParamErrorException("图片单边尺寸不能超过 $MAX_IMAGE_DIMENSION 像素")
                    }
                    if (width.toLong() * height.toLong() > MAX_TOTAL_PIXELS) {
                        throw ParamErrorException("图片总像素超出上限")
                    }
                } finally {
                    reader.dispose()
                }
            }
        } catch (ex: ParamErrorException) {
            throw ex
        } catch (ex: Exception) {
            // 不能确认尺寸时拒绝上传，避免把不可信数据交给完整解码器。
            throw ParamErrorException("无法读取图片尺寸")
        }
    }

    fun matchesMagicBytes(extension: String, header: ByteArray): Boolean {
        if (header.size < 4) return false
        return when (extension) {
            "jpg", "jpeg" -> header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
            "png" -> header[0] == 0x89.toByte() && header[1] == 0x50.toByte() && header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
            "gif" -> header[0] == 0x47.toByte() && header[1] == 0x49.toByte() && header[2] == 0x46.toByte() && header[3] == 0x38.toByte()
            "bmp" -> header[0] == 0x42.toByte() && header[1] == 0x4D.toByte()
            "webp" -> {
                if (header.size < 12) false
                else header[0] == 0x52.toByte() && header[1] == 0x49.toByte() && header[2] == 0x46.toByte() && header[3] == 0x46.toByte() &&
                        header[8] == 0x57.toByte() && header[9] == 0x45.toByte() && header[10] == 0x42.toByte() && header[11] == 0x50.toByte()
            }
            else -> false
        }
    }
}
