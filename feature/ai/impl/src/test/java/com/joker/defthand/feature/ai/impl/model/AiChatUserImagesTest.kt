package com.joker.defthand.feature.ai.impl.model

import com.joker.defthand.feature.ai.api.database.entity.AiMessageTypes
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunMessage
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunPhase
import com.joker.defthand.feature.ai.impl.runtime.agent.coordinator.AgentRunSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.joker.defthand.feature.ai.impl.markdown.text

/**
 * 用户消息图片的模型与持久化测试。
 *
 * 覆盖 data URL 编解码、运行快照注入、消息行写入与历史还原，以及重发时的附件还原。
 *
 * @author Joker.X
 */
class AiChatUserImagesTest {

    @Test
    fun encodeAndDecodeRoundTrip() {
        val images = listOf(DATA_URL, WIDE_DATA_URL)

        assertEquals(images, AiChatImageJson.decode(AiChatImageJson.encode(images)))
    }

    @Test
    fun decodeFallsBackToEmptyOnMalformedJson() {
        assertTrue(AiChatImageJson.decode("not json").isEmpty())
        assertTrue(AiChatImageJson.decode("[]").isEmpty())
        assertTrue(AiChatImageJson.decode(AiChatImageJson.EMPTY).isEmpty())
    }

    @Test
    fun snapshotMapperAttachesImagesToFirstUserEntry() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.User("看看这张图"),
                AgentRunMessage.Assistant(round = 1, text = "收到了", thinking = "", streaming = false),
            ),
        )

        val user = AiChatSnapshotMapper.map(
            snapshot = snapshot,
            runToken = 1L,
            userImages = listOf(DATA_URL),
        ).filterIsInstance<AiChatEntry.User>().single()

        assertEquals(listOf(DATA_URL), user.images)
    }

    @Test
    fun transcriptRowsPersistImagesOnlyOnFirstUserRow() {
        val snapshot = AgentRunSnapshot(
            phase = AgentRunPhase.RUNNING,
            messages = listOf(
                AgentRunMessage.User("看看这张图"),
                AgentRunMessage.Assistant(round = 1, text = "收到了", thinking = "", streaming = false),
            ),
        )

        val rows = AiChatTranscriptMapper.toRows(
            conversationId = "conv",
            fromSortIndex = 0,
            snapshot = snapshot,
            userImages = listOf(DATA_URL),
        )

        assertEquals(AiMessageTypes.USER, rows[0].type)
        assertEquals(listOf(DATA_URL), AiChatImageJson.decode(rows[0].imagesJson))
        assertEquals(AiChatImageJson.EMPTY, rows[1].imagesJson)
    }

    @Test
    fun historyRestoresImagesForTheOwningTurn() {
        val firstRow = row(
            sortIndex = 0,
            type = AiMessageTypes.USER,
            content = "看看这张图",
            imagesJson = AiChatImageJson.encode(listOf(DATA_URL)),
        )
        val assistantRow = row(sortIndex = 1, type = AiMessageTypes.ASSISTANT, content = "收到了")
        val secondUserRow = row(sortIndex = 2, type = AiMessageTypes.USER, content = "再问一句")
        val secondAssistantRow = row(sortIndex = 3, type = AiMessageTypes.ASSISTANT, content = "好的")

        val entries = AiChatTranscriptMapper.toEntries(
            conversationId = "conv",
            rows = listOf(firstRow, assistantRow, secondUserRow, secondAssistantRow),
        )
        val users = entries.filterIsInstance<AiChatEntry.User>()

        assertEquals(listOf(DATA_URL), users[0].images)
        assertTrue(users[1].images.isEmpty())
    }

    @Test
    fun restoreComposerImagesFromDataUrls() {
        val images = listOf(DATA_URL, WIDE_DATA_URL).toComposerImages(prefix = "regen-1")

        assertEquals(2, images.size)
        assertEquals("image/png", images[0].mimeType)
        assertEquals(DATA_URL, images[0].dataUrl)
        assertEquals("regen-1-0", images[0].id)
        assertTrue(images[0].bytes > 0)
    }

    @Test
    fun composerImageRestoreSkipsNonDataUrls() {
        assertTrue(listOf("file:///tmp/a.png", "data:image/png;base64,").toComposerImages("x").isEmpty())
    }

    @Test
    fun userOfTurnResolvesTheMatchingUserMessage() {
        val entries = listOf(
            AiChatEntry.User(key = "u0", text = "第一问", turnIndex = 0),
            AiChatEntry.Assistant(
                key = "a0",
                body = AiAssistantBody(text = "答", streaming = false, failed = false),
                thinking = null,
                tools = emptyList(),
                toolSummary = null,
                status = AiAssistantStatus(phase = AiAssistantPhase.COMPLETED),
                turnIndex = 0,
            ),
            AiChatEntry.User(key = "u1", text = "第二问", turnIndex = 1, images = listOf(DATA_URL)),
        )

        assertEquals("第二问", AiChatMessageActions.userOfTurn(entries, 1)?.text)
        assertEquals(listOf(DATA_URL), AiChatMessageActions.userOfTurn(entries, 1)?.images)
        assertNull(AiChatMessageActions.userOfTurn(entries, 2))
        assertNotNull(AiChatMessageActions.replyOfTurn(entries, 0))
    }

    /**
     * 构造一条历史消息行。
     *
     * @param sortIndex 顺序号
     * @param type 消息类型
     * @param content 正文
     * @param imagesJson 图片列
     * @return 消息行
     * @author Joker.X
     */
    private fun row(
        sortIndex: Int,
        type: String,
        content: String,
        imagesJson: String = AiChatImageJson.EMPTY,
    ) = com.joker.defthand.feature.ai.api.database.entity.AiMessageEntity(
        id = "conv#" + sortIndex,
        conversationId = "conv",
        sortIndex = sortIndex,
        type = type,
        content = content,
        imagesJson = imagesJson,
        createdAt = 1L,
    )

    private companion object {

        /** 1x1 透明 PNG 的 data URL。 */
        const val DATA_URL =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg=="

        /** 另一张合法 PNG 的 data URL，用于多图场景。 */
        const val WIDE_DATA_URL =
            "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=="
    }
}
