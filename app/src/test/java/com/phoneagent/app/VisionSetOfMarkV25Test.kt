package com.phoneagent.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import com.phoneagent.app.agent.AgentOrchestrator
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.control.AnnotatedVisionFrame
import com.phoneagent.app.control.CompactUiNode
import com.phoneagent.app.control.SetOfMarkAnnotator
import com.phoneagent.app.control.SystemActionHandler
import com.phoneagent.app.data.ActionLogDao
import com.phoneagent.app.data.ActionLogEntity
import com.phoneagent.app.data.ChatMessageDao
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.SettingsRepository
import com.phoneagent.app.data.ThemeMode
import com.phoneagent.app.data.VisionMode
import com.phoneagent.app.llm.HybridLlmRouter
import com.phoneagent.app.llm.LlmProvider
import com.phoneagent.app.safety.SafetyGuardrail
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class VisionSetOfMarkV25Test {

    @After
    fun tearDown() {
        AgentAccessibilityService.instance = null
    }

    @Test
    fun setOfMarkAnnotatorDownscalesDrawsBadgesAndBlacksOutPasswordBoxes() {
        val raw = Bitmap.createBitmap(1080, 2160, Bitmap.Config.ARGB_8888)
        raw.eraseColor(Color.WHITE)

        val nodes = listOf(
            CompactUiNode(
                id = 1,
                cls = "ImageButton",
                clickable = true,
                bounds = listOf(100, 200, 300, 340)
            ),
            CompactUiNode(
                id = 2,
                cls = "EditText",
                text = "[PASSWORD]",
                editable = true,
                password = true,
                bounds = listOf(200, 600, 880, 800)
            )
        )

        val frame = SetOfMarkAnnotator.annotateToJpegBase64(
            source = raw,
            nodes = nodes,
            redactPasswords = true,
            maxDimension = 1024
        )

        assertEquals(1080, frame.originalWidth)
        assertEquals(2160, frame.originalHeight)
        assertEquals(512, frame.scaledWidth)
        assertEquals(1024, frame.scaledHeight)
        assertEquals(2, frame.markedNodesCount)
        assertEquals(1, frame.redactedBoxesCount)
        assertTrue(frame.base64Jpeg.isNotBlank())

        // Decode JPEG and confirm password box center was blacked out!
        val jpegBytes = Base64.decode(frame.base64Jpeg, Base64.NO_WRAP)
        val decoded = BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
        assertNotNull(decoded)
        val scale = 1024f / 2160f
        val pwCenterX = (540 * scale).toInt()
        val pwCenterY = (700 * scale).toInt()
        val centerPixel = decoded.getPixel(pwCenterX, pwCenterY)
        assertTrue("Password region should be dark/black after redaction", Color.red(centerPixel) < 25)
        assertTrue(Color.green(centerPixel) < 25)
        assertTrue(Color.blue(centerPixel) < 25)
    }

    @Test
    fun autoVisionHeuristicTriggersAppropriately() {
        val labeledNodes = listOf(
            CompactUiNode(1, "Button", text = "Send", clickable = true, bounds = listOf(0, 0, 100, 50)),
            CompactUiNode(2, "Button", text = "Cancel", clickable = true, bounds = listOf(0, 60, 100, 110)),
            CompactUiNode(3, "EditText", desc = "Message", editable = true, bounds = listOf(0, 120, 200, 180))
        )

        // Well-labeled normal screen on step 1 -> fast text-only mode
        assertFalse(SetOfMarkAnnotator.shouldTriggerAutoVision("Open settings", labeledNodes, sameUiCount = 0))

        // Screen stuck -> trigger Vision
        assertTrue(SetOfMarkAnnotator.shouldTriggerAutoVision("Open settings", labeledNodes, sameUiCount = 1))

        // User asked about visual screen -> trigger Vision
        assertTrue(SetOfMarkAnnotator.shouldTriggerAutoVision("Ekranda nima borligini ayt", labeledNodes, sameUiCount = 0))

        // Unlabeled icon-heavy screen -> trigger Vision
        val unlabeledIcons = listOf(
            CompactUiNode(1, "ImageView", clickable = true, bounds = listOf(0, 0, 80, 80)),
            CompactUiNode(2, "ImageView", clickable = true, bounds = listOf(90, 0, 170, 80))
        )
        assertTrue(SetOfMarkAnnotator.shouldTriggerAutoVision("Tap profile icon", unlabeledIcons, sameUiCount = 0))
    }

    @Test
    fun orchestratorSendsVisionFrameAndExecutesNormalizedCoordinates() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = ctx.getSharedPreferences("v25_vision_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val repo = SettingsRepository(prefs)
        repo.update {
            it.copy(
                visionMode = VisionMode.ALWAYS,
                themeMode = ThemeMode.DARK,
                stepDelayMs = 300,
                maxSteps = 4
            )
        }
        assertEquals(VisionMode.ALWAYS, SettingsRepository(prefs).settings.value.visionMode)
        assertEquals(ThemeMode.DARK, SettingsRepository(prefs).settings.value.themeMode)

        val mockAcc = mockk<AgentAccessibilityService>(relaxed = true)
        AgentAccessibilityService.instance = mockAcc

        // Set foreground app to Telegram so Vision runs immediately on step 1
        val field = AgentAccessibilityService::class.java.getDeclaredField("_currentPackage")
        field.isAccessible = true
        @Suppress("UNCHECKED_CAST")
        val pkgFlow = field.get(null) as MutableStateFlow<String>
        pkgFlow.value = "org.telegram.messenger"

        var stepTick = 1
        every { mockAcc.observeScreenJson(any()) } answers { "[{\"id\":${stepTick++}}]" }
        every { mockAcc.getScreenSize() } returns (1080 to 2400)
        every { mockAcc.tapCoordinates(any(), any()) } returns true
        coEvery { mockAcc.captureAnnotatedVisionFrame(any()) } returns AnnotatedVisionFrame(
            base64Jpeg = "FAKE_JPEG_BASE64_DATA",
            scaledWidth = 460,
            scaledHeight = 1024,
            originalWidth = 1080,
            originalHeight = 2400,
            markedNodesCount = 5,
            redactedBoxesCount = 0
        )

        val receivedImages = mutableListOf<String?>()
        val decisions = ArrayDeque(
            listOf(
                """{"thought":"Tap visual search icon using normalized coords","action":"tap_coordinates","params":{"x":500,"y":250,"normalized":true},"is_done":false}""",
                """{"thought":"Completed","action":"done","params":{},"is_done":true,"message":"Bosildi!"}"""
            )
        )

        val visionProvider = object : LlmProvider {
            override val name: String = "VisionLLM"
            override suspend fun generateNextAction(
                systemPrompt: String,
                userPrompt: String,
                imageBase64Jpeg: String?
            ): Result<String> {
                receivedImages.add(imageBase64Jpeg)
                return Result.success(decisions.removeFirst())
            }
        }

        val logDao = object : ActionLogDao {
            val logs = mutableListOf<ActionLogEntity>()
            override suspend fun insert(log: ActionLogEntity) { logs.add(log) }
            override fun observeRecentLogs(): Flow<List<ActionLogEntity>> = MutableStateFlow(emptyList())
            override suspend fun clearAll() {}
        }
        val chatDao = object : ChatMessageDao {
            override suspend fun insert(message: ChatMessageEntity): Long = 1L
            override fun observeAll(): Flow<List<ChatMessageEntity>> = MutableStateFlow(emptyList())
            override suspend fun getRecent(limit: Int): List<ChatMessageEntity> = emptyList()
            override suspend fun clearAll() {}
            override suspend fun deleteByThread(threadId: Long) {}
            override suspend fun deleteFromMessage(threadId: Long, fromMessageId: Long) {}
            override suspend fun setBookmarked(messageId: Long, bookmarked: Boolean) {}
        override suspend fun updateText(messageId: Long, newText: String) {}
        }
        val router = mockk<HybridLlmRouter> {
            every { activeProvider(any(), true) } returns visionProvider
        }

        val orchestrator = AgentOrchestrator(
            llmRouter = router,
            systemActions = mockk<SystemActionHandler>(relaxed = true),
            safetyGuardrail = SafetyGuardrail(),
            settingsRepo = repo,
            actionLogDao = logDao,
            chatMessageDao = chatDao,
            savedWorkflowDao = mockk(relaxed = true),
            voiceManager = mockk(relaxed = true)
        )

        val result = orchestrator.runTask("Qidiruv belgisini bos")
        pkgFlow.value = ""

        assertEquals("Bosildi!", result)
        assertEquals("FAKE_JPEG_BASE64_DATA", receivedImages.first())
        // 500/1000 * 1080 = 540f, 250/1000 * 2400 = 600f
        verify(exactly = 1) { mockAcc.tapCoordinates(540f, 600f) }
        assertTrue(logDao.logs.first().action.contains("👁"))
    }
}
