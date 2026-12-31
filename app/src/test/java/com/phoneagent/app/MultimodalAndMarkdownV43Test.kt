package com.phoneagent.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.Color as ComposeColor
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.AttachmentKind
import com.phoneagent.app.data.AttachmentProcessor
import com.phoneagent.app.data.ChatAttachment
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SavedWorkflowDao
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import com.phoneagent.app.ui.screens.MarkdownBlock
import com.phoneagent.app.ui.screens.MarkdownParser
import com.phoneagent.app.voice.VoiceManager
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MultimodalAndMarkdownV43Test {

    @Test
    fun markdownParserSplitsHeadingsBulletsParagraphsAndCodeBlocks() {
        val sample = """
            # Sarlavha
            Oddiy **qalin** va `inline` matn.
            - Birinchi band
            * Ikkinchi band
            ```kotlin
            val x = 42
            println(x)
            ```
        """.trimIndent()

        val blocks = MarkdownParser.parseBlocks(sample)
        assertEquals(5, blocks.size)
        assertEquals(MarkdownBlock.Heading(1, "Sarlavha"), blocks[0])
        assertTrue(blocks[1] is MarkdownBlock.Paragraph)
        assertEquals(MarkdownBlock.BulletItem("Birinchi band"), blocks[2])
        assertEquals(MarkdownBlock.BulletItem("Ikkinchi band"), blocks[3])
        val code = blocks[4] as MarkdownBlock.CodeBlock
        assertEquals("kotlin", code.language)
        assertTrue(code.code.contains("val x = 42"))

        val annotated = MarkdownParser.parseInline("Salom **dunyo** va `kod`!", ComposeColor.Gray)
        assertEquals("Salom dunyo va  kod !", annotated.text)
        assertTrue(annotated.spanStyles.size >= 2)
    }

    @Test
    fun attachmentProcessorEncodesImageAndRedactsSensitiveDocumentText() {
        val bmp = Bitmap.createBitmap(1600, 800, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.BLUE)
        val b64 = AttachmentProcessor.encodeBitmapToBase64Jpeg(bmp, maxDimensionPx = 640)
        bmp.recycle()
        assertTrue(b64.isNotBlank())

        val redacted = AttachmentProcessor.prepareDocumentText(
            "Hisobot: karta 8600 1234 5678 9012 va parol 123456",
            redactSensitiveData = true
        )
        assertTrue(redacted.contains("[CARD_REDACTED]"))
        assertTrue(redacted.contains("[OTP_REDACTED]"))
    }

    @Test
    fun orchestratorSendsImageAndTextAttachmentsDirectlyToProvider() = runTest {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v43_attach_${System.nanoTime()}", Context.MODE_PRIVATE)
        val repo = SettingsRepository(prefs)

        var capturedImage: String? = null
        var capturedPrompt = ""
        val fakeProvider = object : LlmProvider {
            override val name: String = "FakeMultimodal"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> {
                capturedImage = imageBase64Jpeg
                capturedPrompt = userPrompt
                return Result.success(
                    """{"thought":"analyzed","action":"chat","params":{},"is_done":true,"message":"**Chek jami:** 45 000 so'm"}"""
                )
            }
        }
        val router = mockk<HybridLlmRouter>()
        every { router.activeProvider(any(), any()) } returns fakeProvider

        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            settingsRepo = repo,
            actionLogDao = object : ActionLogDao {
                override suspend fun insert(log: ActionLogEntity) {}
                override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = MutableStateFlow(emptyList())
                override suspend fun clearAll() {}
            },
            chatMessageDao = object : ChatMessageDao {
                override suspend fun insert(message: ChatMessageEntity): Long = 1L
                override fun observeAll(): Flow<List<ChatMessageEntity>> = MutableStateFlow(emptyList())
                override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = emptyList()
                override suspend fun clearAll() {}
                override suspend fun deleteByThread(threadId: Long) {}
                override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {}
                override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
            },
            savedWorkflowDao = mockk<SavedWorkflowDao>(relaxed = true),
            systemActions = mockk<SystemActionHandler>(relaxed = true),
            safetyGuardrail = SafetyGuardrail(),
            voiceManager = mockk<VoiceManager>(relaxed = true)
        )

        val attachment = ChatAttachment(
            displayName = "receipt.jpg",
            mimeType = "image/jpeg",
            kind = AttachmentKind.IMAGE,
            imageBase64Jpeg = "ZmFrZV9qcGVn",
            extractedText = "Total: 45,000 UZS"
        )
        val reply = orchestrator.runTask("Summani ayt", attachment = attachment)
        assertEquals("**Chek jami:** 45 000 so'm", reply)
        assertNotNull(capturedImage)
        assertEquals("ZmFrZV9qcGVn", capturedImage)
        assertTrue(capturedPrompt.contains("receipt.jpg"))
        assertTrue(capturedPrompt.contains("Total: 45,000 UZS"))
    }
}
