package com.joker.defthand.feature.ai.impl.runtime.skill

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 技能文本读取结果。
 *
 * 区分「不是文本」与「超过上限」两类失败：前者应提示换文件，后者应提示文件过大，
 * 两者合并会让调用方无法给出正确建议。
 *
 * @author Joker.X
 */
internal sealed interface SkillTextRead {

    /**
     * 读取到文本。
     *
     * @param text 文本内容
     * @author Joker.X
     */
    data class Text(val text: String) : SkillTextRead

    /** 文件不存在。 */
    data object NotFound : SkillTextRead

    /** 内容不是 UTF-8 文本。 */
    data object Binary : SkillTextRead

    /** 内容超过读取上限。 */
    data object TooLarge : SkillTextRead

    /** 读取失败。 */
    data object Failed : SkillTextRead
}

/**
 * 技能文本解码。
 *
 * 技能包来自外部，内容必须按严格 UTF-8 解码：宽松解码会把二进制误当文本喂给模型，
 * 读取同时受字节上限约束，避免单个超大资源占满内存。日志不记录技能内容。
 *
 * @author Joker.X
 */
internal object SkillTextDecoder {

    /** 技能说明文件名单次读取字节上限。 */
    const val MAX_SKILL_BYTES: Int = 1 * 1024 * 1024

    /** 技能资源单次读取字节上限。 */
    const val MAX_RESOURCE_BYTES: Int = 4 * 1024 * 1024

    /** 读取缓冲大小。 */
    private const val READ_BUFFER_BYTES = 8 * 1024

    /**
     * 从输入流按字节上限读取文本。
     *
     * @param input 输入流，读取后由调用方负责关闭
     * @param maxBytes 字节上限
     * @return 读取结果
     * @author Joker.X
     */
    fun read(input: InputStream, maxBytes: Int): SkillTextRead {
        val bytes = try {
            input.use { stream ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(READ_BUFFER_BYTES)
                var total = 0
                while (true) {
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) return SkillTextRead.TooLarge
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
        } catch (_: FileNotFoundException) {
            return SkillTextRead.NotFound
        } catch (_: IOException) {
            return SkillTextRead.Failed
        } catch (_: SecurityException) {
            return SkillTextRead.Failed
        }
        return decode(bytes)
    }

    /**
     * 读取普通文件为文本。
     *
     * @param file 目标文件
     * @param maxBytes 字节上限
     * @return 读取结果
     * @author Joker.X
     */
    fun readFile(file: File, maxBytes: Int): SkillTextRead {
        if (!file.isFile) return SkillTextRead.NotFound
        if (file.length() > maxBytes) return SkillTextRead.TooLarge
        return read(file.inputStream(), maxBytes)
    }

    /**
     * 严格解码 UTF-8 字节。
     *
     * @param bytes 原始字节
     * @return 读取结果，非法编码时为 [SkillTextRead.Binary]
     * @author Joker.X
     */
    fun decode(bytes: ByteArray): SkillTextRead {
        val decoder = Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        return try {
            SkillTextRead.Text(decoder.decode(ByteBuffer.wrap(bytes)).toString())
        } catch (_: CharacterCodingException) {
            SkillTextRead.Binary
        }
    }
}
