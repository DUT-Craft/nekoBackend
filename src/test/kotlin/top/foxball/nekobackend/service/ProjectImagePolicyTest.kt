package top.foxball.nekobackend.service

import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockMultipartFile
import top.foxball.nekobackend.handlder.ParamErrorException
import top.foxball.nekobackend.service.project.ProjectImagePolicy
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import javax.imageio.ImageIO

class ProjectImagePolicyTest {

    @Test
    fun `accepts a decodable image within the dimension limit`() {
        val file = MockMultipartFile("file", "cover.png", "image/png", onePixelPng())

        assertDoesNotThrow { ProjectImagePolicy.validate(file) }
    }

    @Test
    fun `rejects an oversized image before full decoding`() {
        val bytes = onePixelPng().also {
            writeInt(it, 16, 8_001)
            rewriteIhdrCrc(it)
        }
        val file = MockMultipartFile("file", "oversized.png", "image/png", bytes)

        assertThrows(ParamErrorException::class.java) {
            ProjectImagePolicy.validate(file)
        }
    }

    private fun onePixelPng(): ByteArray {
        val output = ByteArrayOutputStream()
        ImageIO.write(BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB), "png", output)
        return output.toByteArray()
    }

    private fun rewriteIhdrCrc(bytes: ByteArray) {
        val crc = CRC32().apply { update(bytes, 12, 17) }.value.toInt()
        writeInt(bytes, 29, crc)
    }

    private fun writeInt(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = (value ushr 24).toByte()
        bytes[offset + 1] = (value ushr 16).toByte()
        bytes[offset + 2] = (value ushr 8).toByte()
        bytes[offset + 3] = value.toByte()
    }
}
