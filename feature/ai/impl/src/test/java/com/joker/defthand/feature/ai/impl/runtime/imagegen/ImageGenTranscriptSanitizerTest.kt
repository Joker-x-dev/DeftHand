package com.joker.defthand.feature.ai.impl.runtime.imagegen

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * 生图会话参数脱敏测试。
 *
 * 核对写库摘要不包含内联图片数据与本地路径，同时保留提示词与引用语义。
 *
 * @author Joker.X
 */
class ImageGenTranscriptSanitizerTest {

    @Test
    fun redactsInlineImageAndLocalPathButKeepsSemanticReferences() {
        val raw = "{\"prompt\":\"edit this\",\"count\":2,\"reference_images\":[\"data:image/png;base64,AAAA\",\"/storage/emulated/0/DCIM/secret.png\",\"img_123\",\"latest_user_image\",\"latest_generated_image\"]}"
        val sanitized = ImageGenTranscriptSanitizer.sanitize(raw)
        val text = sanitized!!
        assertFalse(text.contains("AAAA"))
        assertFalse(text.contains("DCIM"))
        val obj = Json.parseToJsonElement(text).jsonObject
        val refs = obj["reference_images"]!!.jsonArray.map { it.jsonPrimitive.content }
        assertEquals(listOf("<inline-image>", "<local-image>", "img_123", "latest_user_image", "latest_generated_image"), refs)
        assertTrue(text.contains("edit this"))
        assertNull(ImageGenTranscriptSanitizer.sanitize(null))
        assertEquals("plain", ImageGenTranscriptSanitizer.sanitize("plain"))
    }
}
