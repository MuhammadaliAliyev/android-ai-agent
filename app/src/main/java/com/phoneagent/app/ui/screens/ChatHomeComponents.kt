package com.phoneagent.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.foundation.layout.Box as ReminderBox
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phoneagent.app.agent.ChatMessage
import com.phoneagent.app.agent.TraceItem
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.AssistantTone
import com.phoneagent.app.data.ChatFontScale
import com.phoneagent.app.data.ChatMessageEntity
import com.phoneagent.app.data.ChatThread
import com.phoneagent.app.data.ChatUtilities
import com.phoneagent.app.data.PersonalizationHelpers
import com.phoneagent.app.data.SttEngine
import com.phoneagent.app.data.TtsEngine
import com.phoneagent.app.data.VisionMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

internal fun getCategorizedTemplates(isUz: Boolean): List<Pair<String, List<String>>> {
    return if (isUz) {
        listOf(
            "💬 Suhbat" to listOf(
                "Salom! Bugun samarali ishlash uchun 3 ta maslahat ber",
                "Ingliz tilida kundalik suhbatni mashq qilaylik",
                "Sun'iy intellekt agentlari qanday ishlaydi? Qisqa tushuntir"
            ),
            "📱 Tizim" to listOf(
                "Chiroqni yoq",
                "Wi-Fi sozlamalarini och",
                "Bluetooth sozlamalarini och",
                "Soat 07:30 ga budilnik qo'y",
                "Oxirgi Telegram xabarini o'qib ber"
            ),
            "👁 Vision & Ilovalar" to listOf(
                "Ekranda nima borligini ko'rib tushuntirib ber",
                "Telegramni och",
                "YouTube'ni ochib tinchlantiruvchi musiqa qidir",
                "Chrome brauzerini och"
            )
        )
    } else {
        listOf(
            "💬 Chat" to listOf(
                "Hello! Give me 3 productivity tips for today",
                "Let's practice conversational English together",
                "Explain briefly how multimodal AI agents work"
            ),
            "📱 System" to listOf(
                "Turn on flashlight",
                "Open Wi-Fi settings",
                "Open Bluetooth settings",
                "Set an alarm for 07:30",
                "Read my latest Telegram notification"
            ),
            "👁 Vision & Apps" to listOf(
                "Look at the screen and describe what you see",
                "Open Telegram",
                "Open YouTube and search relaxing music",
                "Open Chrome browser"
            )
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EmptyAssistantWelcome(
    isUz: Boolean,
    customCommands: List<String>,
    currentInput: String,
    onSelectCommand: (String) -> Unit,
    onSaveCurrentAsQuick: () -> Unit,
    onRemoveCustomCommand: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val categories = remember(isUz) { getCategorizedTemplates(isUz) }
    var selectedCategory by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center
    ) {
        ElevatedCard(
            shape = RoundedCornerShape(22.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = if (isUz) "Salom! Men PhoneAgent AI v4.9 yordamchisiman ✦"
                    else "Hello! I'm PhoneAgent AI v4.9 ✦",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isUz) {
                        "Suhbatlashing, ✨ Live rejimda ovozli gaplashing, bildirishnomalarni o'qing, makroslar yarating yoki 👁 Vision orqali telefonni boshqaring!"
                    } else {
                        "Chat naturally, talk hands-free with ✨ Live voice, read notifications, automate saved macros, or control apps with 👁 Vision!"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            categories.forEachIndexed { idx, (title, _) ->
                FilterChip(
                    selected = selectedCategory == idx,
                    onClick = { selectedCategory = idx },
                    label = { Text(title) }
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        val activeItems = categories.getOrNull(selectedCategory)?.second.orEmpty()
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            activeItems.forEach { cmd ->
                AssistChip(
                    onClick = { onSelectCommand(cmd) },
                    label = { Text(cmd) }
                )
            }
        }

        if (customCommands.isNotEmpty() || currentInput.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isUz) "⭐ Saqlangan buyruqlarim:" else "⭐ Saved shortcuts:",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                if (currentInput.isNotBlank()) {
                    TextButton(onClick = onSaveCurrentAsQuick) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (isUz) "Saqlash" else "Pin current")
                    }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                customCommands.forEach { saved ->
                    InputChip(
                        selected = false,
                        onClick = { onSelectCommand(saved) },
                        label = { Text(saved) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Remove",
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { onRemoveCustomCommand(saved) }
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
internal fun QuickTextTemplatesRow(
    isUz: Boolean,
    onSelectTemplate: (com.phoneagent.app.data.QuickTextTemplate) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        com.phoneagent.app.data.QuickTextTemplate.entries.forEach { tpl ->
            AssistChip(
                onClick = { onSelectTemplate(tpl) },
                label = {
                    Text(
                        text = tpl.chipLabel(isUz),
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                modifier = Modifier.testTag("template_chip_${tpl.id}")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickPromptsSheetContent(
    isUz: Boolean,
    customCommands: List<String>,
    onSelectPrompt: (String) -> Unit,
    onSelectTextTemplate: (com.phoneagent.app.data.QuickTextTemplate) -> Unit = {},
    onAddCustomPrompt: (String) -> Unit,
    onRemoveCustomPrompt: (String) -> Unit
) {
    val categories = remember(isUz) { getCategorizedTemplates(isUz) }
    var newShortcut by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (isUz) "⚡ Tezkor buyruqlar va shablonlar" else "⚡ Quick Prompts & Templates",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = if (isUz) "✨ Matn shablonlari (1 bosishda)" else "✨ 1-Tap Text Helpers",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            com.phoneagent.app.data.QuickTextTemplate.entries.forEach { tpl ->
                AssistChip(
                    onClick = { onSelectTextTemplate(tpl) },
                    label = { Text(tpl.chipLabel(isUz)) }
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newShortcut,
                onValueChange = { newShortcut = it },
                placeholder = {
                    Text(if (isUz) "Yangi tezkor buyruq qo'shish..." else "Save a custom shortcut...")
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(
                onClick = {
                    if (newShortcut.isNotBlank()) {
                        onAddCustomPrompt(newShortcut)
                        newShortcut = ""
                    }
                }
            ) {
                Text(if (isUz) "Saqlash" else "Save")
            }
        }

        if (customCommands.isNotEmpty()) {
            Text(
                text = if (isUz) "⭐ Saqlanganlar" else "⭐ Saved Shortcuts",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                customCommands.forEach { cmd ->
                    InputChip(
                        selected = false,
                        onClick = { onSelectPrompt(cmd) },
                        label = { Text(cmd) },
                        trailingIcon = {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Remove",
                                modifier = Modifier
                                    .size(15.dp)
                                    .clickable { onRemoveCustomPrompt(cmd) }
                            )
                        }
                    )
                }
            }
        }

        categories.forEach { (catTitle, items) ->
            Text(
                text = catTitle,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items.forEach { item ->
                    AssistChip(
                        onClick = { onSelectPrompt(item) },
                        label = { Text(item) }
                    )
                }
            }
        }

        Spacer(Modifier.height(18.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickTuningSheetContent(
    settings: AgentSettings,
    isUz: Boolean,
    onUpdate: ((AgentSettings) -> AgentSettings) -> Unit,
    onOpenFullSettings: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (isUz) "Tezkor sozlash" else "Quick Tuning",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onOpenFullSettings) {
                Text(if (isUz) "Barcha sozlamalar →" else "All Settings →")
            }
        }

        Text(
            text = if (isUz) "🎭 SI javob uslubi:" else "🎭 Assistant Tone:",
            style = MaterialTheme.typography.labelLarge
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AssistantTone.entries.forEach { tone ->
                FilterChip(
                    selected = settings.assistantTone == tone,
                    onClick = { onUpdate { it.copy(assistantTone = tone) } },
                    label = {
                        Text(
                            text = PersonalizationHelpers.toneLabel(tone, isUz),
                            style = MaterialTheme.typography.labelMedium
                        )
                    },
                    modifier = Modifier.testTag("quick_tone_${tone.name.lowercase()}")
                )
            }
        }

        Text(
            text = if (isUz) "🔤 Chat shrift o'lchami:" else "🔤 Chat Font Size:",
            style = MaterialTheme.typography.labelLarge
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ChatFontScale.entries.forEach { scale ->
                FilterChip(
                    selected = settings.chatFontScale == scale,
                    onClick = { onUpdate { it.copy(chatFontScale = scale) } },
                    label = { Text(PersonalizationHelpers.fontScaleLabel(scale, isUz)) },
                    modifier = Modifier.testTag("quick_font_${scale.name.lowercase()}")
                )
            }
        }

        HorizontalDivider()

        Text(
            text = if (isUz) "👁 Vision (Ekran ko'rish) rejimi:" else "👁 Vision Screen Mode:",
            style = MaterialTheme.typography.labelLarge
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VisionMode.entries.forEach { mode ->
                val label = when (mode) {
                    VisionMode.OFF -> if (isUz) "O'chiq" else "Off"
                    VisionMode.AUTO_FALLBACK -> if (isUz) "Aqlli Avto" else "Smart Auto"
                    VisionMode.ALWAYS -> if (isUz) "Har doim" else "Always"
                }
                FilterChip(
                    selected = settings.visionMode == mode,
                    onClick = { onUpdate { it.copy(visionMode = mode) } },
                    label = { Text(label) }
                )
            }
        }

        HorizontalDivider()

        Text(
            text = if (isUz) "Maksimal qadamlar (Max Steps): ${settings.maxSteps}"
            else "Max Steps: ${settings.maxSteps}",
            style = MaterialTheme.typography.labelLarge
        )
        Slider(
            value = settings.maxSteps.toFloat(),
            onValueChange = { v -> onUpdate { it.copy(maxSteps = v.roundToInt()) } },
            valueRange = 3f..50f
        )

        SettingSwitchRow(
            title = if (isUz) "Cloud AI Audio STT (Aniq o'zbekcha)" else "Cloud AI Audio STT",
            subtitle = if (isUz) "Gemini Audio yoki Whisper orqali aniq ovoz tanish"
            else "High-accuracy speech recognition via Gemini Audio / Whisper",
            checked = settings.sttEngine == SttEngine.CLOUD_AI_AUDIO,
            onCheckedChange = { enabled ->
                onUpdate {
                    it.copy(sttEngine = if (enabled) SttEngine.CLOUD_AI_AUDIO else SttEngine.ANDROID_NATIVE)
                }
            }
        )

        SettingSwitchRow(
            title = if (isUz) "Ovozli javob (TTS)" else "Voice Reply (TTS)",
            subtitle = if (isUz) "Javoblarni ovoz chiqarib o'qish" else "Read assistant replies aloud",
            checked = settings.voiceOutputEnabled,
            onCheckedChange = { checked -> onUpdate { it.copy(voiceOutputEnabled = checked) } }
        )

        if (settings.voiceOutputEnabled) {
            SettingSwitchRow(
                title = if (isUz) "⚡ Gapma-gap tezkor ovoz" else "⚡ Streaming Sentence TTS",
                subtitle = if (isUz) "Birinchi jumla tayyor bo'lishi bilan darhol o'qiydi"
                else "Speak the first sentence immediately while text streams",
                checked = settings.streamingTtsEnabled,
                onCheckedChange = { enabled -> onUpdate { it.copy(streamingTtsEnabled = enabled) } }
            )
            SettingSwitchRow(
                title = if (isUz) "Cloud AI TTS (${settings.ttsVoiceName})" else "Cloud AI TTS (${settings.ttsVoiceName})",
                subtitle = if (isUz) "API model (${settings.ttsModelName}) orqali tabiiy ovoz"
                else "Natural speech via API model (${settings.ttsModelName})",
                checked = settings.ttsEngine == TtsEngine.CLOUD_AI,
                onCheckedChange = { enabled ->
                    onUpdate {
                        it.copy(ttsEngine = if (enabled) TtsEngine.CLOUD_AI else TtsEngine.ANDROID_NATIVE)
                    }
                }
            )
        }

        SettingSwitchRow(
            title = if (isUz) "🌐 Jonli Internet Qidiruv" else "🌐 Live Web Search",
            subtitle = if (isUz) "Google Search Grounding va veb-sahifa xulosasi"
            else "Google Search grounding and live webpage reader",
            checked = settings.webSearchEnabled,
            onCheckedChange = { enabled -> onUpdate { it.copy(webSearchEnabled = enabled) } }
        )

        SettingSwitchRow(
            title = if (isUz) "⚡ Tezkor oflayn buyruqlar (0 token)" else "⚡ Instant Offline Commands",
            subtitle = if (isUz) "Chiroq, ovoz, taymer, kalkulyatorni API'siz bir zumda bajaradi"
            else "Run flashlight, volume, timers & calculator locally in <10ms",
            checked = settings.instantLocalCommandsEnabled,
            onCheckedChange = { enabled -> onUpdate { it.copy(instantLocalCommandsEnabled = enabled) } }
        )

        SettingSwitchRow(
            title = if (isUz) "📳 Yumshoq tebranish" else "📳 Haptic Feedback",
            subtitle = if (isUz) "Yuborish va mikrofon bosilganda sezgir tebranish"
            else "Subtle tactile feedback on mic, send, and safety prompts",
            checked = settings.hapticFeedbackEnabled,
            onCheckedChange = { enabled -> onUpdate { it.copy(hapticFeedbackEnabled = enabled) } }
        )

        Spacer(Modifier.height(16.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatMessageBubble(
    msg: ChatMessage,
    isUz: Boolean,
    isSpeaking: Boolean,
    isCopied: Boolean,
    isRunning: Boolean = false,
    hasBackupApi: Boolean = false,
    hasLocalModel: Boolean = false,
    fontScale: Float = 1.0f,
    onCopy: () -> Unit,
    onEditToInput: () -> Unit,
    onSpeak: () -> Unit,
    onRetry: () -> Unit,
    onShare: () -> Unit = {},
    onRegenerate: () -> Unit = {},
    onToggleBookmark: () -> Unit = {},
    onQuote: () -> Unit = {},
    onToggleChecklistLine: ((Int) -> Unit)? = null,
    onSaveTasksToMyList: (List<String>) -> Unit = {},
    isHighlightedSearchMatch: Boolean = false,
    onEntityAction: (com.phoneagent.app.data.MessageEntityAction) -> Unit = {},
    onRecoveryAction: (com.phoneagent.app.data.ErrorRecoveryAction) -> Unit = {}
) {
    val align = if (msg.isUser) Alignment.End else Alignment.Start
    val bgColor = when {
        msg.isUser -> MaterialTheme.colorScheme.primary
        msg.isError -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val textColor = when {
        msg.isUser -> MaterialTheme.colorScheme.onPrimary
        msg.isError -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
    val userTextStyle = MaterialTheme.typography.bodyMedium.let { s ->
        if (fontScale == 1.0f) s else s.copy(
            fontSize = if (s.fontSize.isSp) s.fontSize * fontScale else s.fontSize,
            lineHeight = if (s.lineHeight.isSp) s.lineHeight * fontScale else s.lineHeight
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = align
    ) {
        Surface(
            color = bgColor,
            border = if (isHighlightedSearchMatch) {
                androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.tertiary)
            } else null,
            shape = RoundedCornerShape(
                topStart = 18.dp,
                topEnd = 18.dp,
                bottomStart = if (msg.isUser) 18.dp else 4.dp,
                bottomEnd = if (msg.isUser) 4.dp else 18.dp
            ),
            modifier = Modifier.widthIn(max = 332.dp)
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (msg.isUser) {
                    Text(
                        text = msg.text,
                        color = textColor,
                        style = userTextStyle
                    )
                } else {
                    MarkdownChatText(
                        text = msg.text,
                        textColor = textColor,
                        fontScale = fontScale,
                        onToggleChecklistLine = if (msg.id > 0L) onToggleChecklistLine else null
                    )
                    if (!msg.isError && msg.id > 0L) {
                        val pendingTasks = remember(msg.text) {
                            com.phoneagent.app.data.SmartTasksHelper.extractPendingChecklistTitles(msg.text)
                        }
                        if (pendingTasks.isNotEmpty()) {
                            Spacer(Modifier.height(6.dp))
                            AssistChip(
                                onClick = { onSaveTasksToMyList(pendingTasks) },
                                label = {
                                    Text(
                                        text = if (isUz) "✅ Vazifalarimga qo'shish (${pendingTasks.size})"
                                        else "✅ Save ${pendingTasks.size} to My Tasks",
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("save_bubble_tasks_${msg.id}")
                            )
                        }
                        val entityActions = remember(msg.text, isUz) {
                            com.phoneagent.app.data.ChatEnhancementsHelper.extractEntityActions(msg.text, isUz)
                        }
                        if (entityActions.isNotEmpty()) {
                            Spacer(Modifier.height(4.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                entityActions.forEachIndexed { idx, entity ->
                                    AssistChip(
                                        onClick = { onEntityAction(entity) },
                                        label = {
                                            Text(
                                                text = entity.label,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        modifier = Modifier
                                            .height(28.dp)
                                            .testTag("entity_action_${msg.id}_$idx")
                                    )
                                }
                            }
                        }
                    }
                    if (msg.isError && msg.id > 0L) {
                        val diagnosis = remember(msg.text, isUz, hasBackupApi, hasLocalModel) {
                            com.phoneagent.app.data.ErrorRecoveryHelper.diagnose(
                                rawError = msg.text,
                                isUz = isUz,
                                hasBackupApi = hasBackupApi,
                                hasLocalModel = hasLocalModel
                            )
                        }
                        val preferLocal = !hasBackupApi && hasLocalModel
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "💡 ${diagnosis.summary}",
                            style = MaterialTheme.typography.labelMedium,
                            color = textColor,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            AssistChip(
                                onClick = { onRecoveryAction(diagnosis.primaryAction) },
                                enabled = !isRunning || diagnosis.primaryAction != com.phoneagent.app.data.ErrorRecoveryAction.RETRY_MESSAGE,
                                label = {
                                    Text(
                                        text = diagnosis.actionLabel(diagnosis.primaryAction, isUz, preferLocal),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("error_recovery_primary_${msg.id}")
                            )
                            diagnosis.secondaryAction?.let { sec ->
                                AssistChip(
                                    onClick = { onRecoveryAction(sec) },
                                    enabled = !isRunning || sec != com.phoneagent.app.data.ErrorRecoveryAction.RETRY_MESSAGE,
                                    label = {
                                        Text(
                                            text = diagnosis.actionLabel(sec, isUz, preferLocal),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    },
                                    modifier = Modifier.testTag("error_recovery_secondary_${msg.id}")
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = timeFormatter.format(Date(msg.timestamp)),
                        style = MaterialTheme.typography.labelSmall,
                        color = textColor.copy(alpha = 0.65f)
                    )
                    if (!msg.isUser && msg.stepsExecuted > 0) {
                        Text(
                            text = if (isUz) "• ${msg.stepsExecuted} qadam" else "• ${msg.stepsExecuted} steps",
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.75f)
                        )
                    }
                    if (!msg.isUser && msg.latencyMs > 0L) {
                        val speedLabel = if (msg.latencyMs < 100L) {
                            if (isUz) "• ⚡ Oflayn" else "• ⚡ Instant"
                        } else {
                            String.format(Locale.US, "• ⚡ %.1fs", msg.latencyMs / 1000.0)
                        }
                        Text(
                            text = speedLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = textColor.copy(alpha = 0.75f)
                        )
                    }
                    Spacer(Modifier.weight(1f))

                    if (msg.id > 0L) {
                        IconButton(
                            onClick = onQuote,
                            modifier = Modifier
                                .size(26.dp)
                                .testTag("msg_quote_${msg.id}")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Reply,
                                contentDescription = if (isUz) "Iqtibos olish" else "Quote & ask",
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        IconButton(
                            onClick = onToggleBookmark,
                            modifier = Modifier
                                .size(26.dp)
                                .testTag("msg_bookmark_${msg.id}")
                        ) {
                            Icon(
                                imageVector = if (msg.isBookmarked) Icons.Default.Star else Icons.Default.StarBorder,
                                contentDescription = if (msg.isBookmarked) {
                                    if (isUz) "Saqlangandan olib tashlash" else "Remove bookmark"
                                } else {
                                    if (isUz) "Saqlash" else "Bookmark"
                                },
                                tint = if (msg.isBookmarked) Color(0xFFF59E0B) else textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    IconButton(onClick = onCopy, modifier = Modifier.size(26.dp)) {
                        Icon(
                            imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = if (isUz) "Nusxalash" else "Copy",
                            tint = textColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    if (!msg.isUser && msg.id > 0L) {
                        IconButton(onClick = onSpeak, modifier = Modifier.size(26.dp)) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeaking) "Stop TTS" else if (isUz) "O'qib berish" else "Speak",
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier
                                .size(26.dp)
                                .testTag("msg_share_${msg.id}")
                        ) {
                            Icon(
                                Icons.Default.Share,
                                contentDescription = if (isUz) "Ulashish" else "Share",
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        IconButton(
                            onClick = onRegenerate,
                            enabled = !isRunning,
                            modifier = Modifier
                                .size(26.dp)
                                .testTag("msg_regenerate_${msg.id}")
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = if (isUz) "Qayta javob" else "Regenerate",
                                tint = textColor.copy(alpha = if (isRunning) 0.35f else 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    } else if (msg.isUser) {
                        IconButton(
                            onClick = onEditToInput,
                            enabled = !isRunning,
                            modifier = Modifier
                                .size(26.dp)
                                .testTag("msg_edit_${msg.id}")
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = if (isUz) "Tahrirlab yuborish" else "Edit & resend",
                                tint = textColor.copy(alpha = if (isRunning) 0.35f else 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        IconButton(
                            onClick = onRetry,
                            enabled = !isRunning,
                            modifier = Modifier.size(26.dp)
                        ) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = if (isUz) "Qayta yuborish" else "Re-run",
                                tint = textColor.copy(alpha = if (isRunning) 0.35f else 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun LiveExecutionTraceCard(
    isUz: Boolean,
    isRunning: Boolean,
    isVisionActive: Boolean,
    currentStep: Int,
    maxSteps: Int,
    statusMessage: String,
    trace: List<TraceItem>
) {
    var expanded by remember { mutableStateOf(true) }

    ElevatedCard(
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clickable { expanded = !expanded }
            ) {
                if (isRunning) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = if (isRunning) statusMessage
                    else if (isUz) "Bajarilgan qadamlar (${trace.size}/$maxSteps)"
                    else "Execution Trace (${trace.size}/$maxSteps)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                if (isVisionActive || trace.any { it.usedVision }) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.RemoveRedEye,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Vision",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }
            if (isRunning && maxSteps > 0) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { (currentStep.toFloat() / maxSteps.toFloat()).coerceIn(0.05f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
            }
            if (expanded && trace.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                trace.takeLast(6).forEach { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        StatusPill(status = item.status)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            val visionTag = if (item.usedVision) " • 👁 Vision" else ""
                            Text(
                                text = "#${item.step} • ${item.action}$visionTag",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (item.thought.isNotBlank()) {
                                Text(
                                    text = item.thought,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChatSearchSheetContent(
    isUz: Boolean,
    allMessages: List<ChatMessageEntity>,
    threads: List<ChatThread>,
    onSelectThread: (Long) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val hits = remember(query, allMessages, threads) {
        ChatUtilities.searchChatMessages(
            messages = allMessages,
            threads = threads,
            query = query
        )
    }
    val dateFmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (isUz) "🔍 Suhbatlardan qidirish" else "🔍 Search Conversations",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            leadingIcon = {
                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            trailingIcon = if (query.isNotEmpty()) {
                {
                    IconButton(onClick = { query = "" }, modifier = Modifier.size(26.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                    }
                }
            } else null,
            placeholder = {
                Text(if (isUz) "Kalit so'z yozing..." else "Search messages or chat titles...")
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("chat_search_input")
        )

        when {
            query.isBlank() -> {
                Text(
                    text = if (isUz) {
                        "Barcha suhbatlar (${threads.size}) va xabarlar (${allMessages.size}) bo'ylab tezkor qidiruv."
                    } else {
                        "Instant search across all chats (${threads.size}) and messages (${allMessages.size})."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            hits.isEmpty() -> {
                Text(
                    text = if (isUz) "Hech narsa topilmadi." else "No matching messages found.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            else -> {
                Text(
                    text = if (isUz) "${hits.size} ta natija topildi" else "${hits.size} matches found",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                hits.forEach { hit ->
                    ElevatedCard(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectThread(hit.threadId) }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "💬 ${hit.threadTitle}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = dateFmt.format(Date(hit.timestamp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = (if (hit.isUser) "👤 " else "✦ ") + hit.snippet,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
internal fun BookmarkedMessagesSheetContent(
    isUz: Boolean,
    bookmarkedMessages: List<ChatMessageEntity>,
    threads: List<ChatThread>,
    onCopy: (String) -> Unit,
    onShare: (String) -> Unit,
    onOpenThread: (Long) -> Unit,
    onRemoveBookmark: (Long) -> Unit
) {
    var filterQuery by rememberSaveable { mutableStateOf("") }
    val threadTitles = remember(threads) { threads.associate { it.id to it.title } }
    val filtered = remember(bookmarkedMessages, filterQuery) {
        PersonalizationHelpers.filterBookmarkedMessages(bookmarkedMessages, filterQuery)
    }
    val dateFmt = remember { SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.Star,
                contentDescription = null,
                tint = Color(0xFFF59E0B),
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isUz) "Saqlangan javoblar (${bookmarkedMessages.size})"
                else "Saved Messages (${bookmarkedMessages.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (bookmarkedMessages.isNotEmpty()) {
            OutlinedTextField(
                value = filterQuery,
                onValueChange = { filterQuery = it },
                placeholder = {
                    Text(if (isUz) "Saqlanganlardan qidirish..." else "Filter saved messages...")
                },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = if (filterQuery.isNotEmpty()) {
                    {
                        IconButton(onClick = { filterQuery = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear")
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bookmarks_filter_input")
            )
        }

        if (filtered.isEmpty()) {
            Text(
                text = if (bookmarkedMessages.isEmpty()) {
                    if (isUz) "Hozircha saqlangan xabar yo'q. Muhim javob ostidagi ⭐ belgisini bosing — u avtomatik tozalashda ham o'chib ketmaydi."
                    else "No saved messages yet. Tap ⭐ on any chat bubble to pin it here (immune to auto-pruning)."
                } else {
                    if (isUz) "Mos saqlangan xabar topilmadi." else "No matching saved messages."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filtered.forEach { item ->
                    val title = threadTitles[item.threadId] ?: if (isUz) "Suhbat" else "Chat"
                    ElevatedCard(
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenThread(item.threadId) }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "💬 $title",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = dateFmt.format(Date(item.timestamp)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = (if (item.isUser) "👤 " else "✦ ") + item.text,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 5,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(
                                    onClick = { onCopy(item.text) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.ContentCopy,
                                        contentDescription = if (isUz) "Nusxalash" else "Copy",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onShare(item.text) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Share,
                                        contentDescription = if (isUz) "Ulashish" else "Share",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onRemoveBookmark(item.id) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Star,
                                        contentDescription = if (isUz) "Olib tashlash" else "Unbookmark",
                                        tint = Color(0xFFF59E0B),
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
internal fun SmartTasksSheetContent(
    isUz: Boolean,
    tasks: List<com.phoneagent.app.data.SmartTaskItem>,
    onAddTask: (String) -> Unit,
    onToggleTask: (Long) -> Unit,
    onDeleteTask: (Long) -> Unit,
    onClearCompleted: () -> Unit,
    onSetReminder: (Long, Long) -> Unit = { _, _ -> }
) {
    var newTaskInput by rememberSaveable { mutableStateOf("") }
    var reminderMenuTaskId by remember { mutableStateOf<Long?>(null) }
    val pendingCount = tasks.count { !it.isDone }
    val doneCount = tasks.count { it.isDone }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .testTag("smart_tasks_sheet"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = if (isUz) "✅ Vazifalarim ($pendingCount ta ochiq)" else "✅ My Tasks ($pendingCount open)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isUz) "☀️ Kunlik xulosada avtomatik eslatiladi"
                    else "Automatically included in your ☀️ Daily Brief",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (doneCount > 0) {
                TextButton(
                    onClick = onClearCompleted,
                    modifier = Modifier.testTag("clear_completed_tasks_button")
                ) {
                    Text(if (isUz) "Bajarilganlarni o'chirish" else "Clear Done")
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = newTaskInput,
                onValueChange = { newTaskInput = it },
                placeholder = {
                    Text(if (isUz) "Yangi vazifa yozing..." else "Add a new task...")
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .testTag("new_task_input")
            )
            FilledTonalButton(
                onClick = {
                    val clean = newTaskInput.trim()
                    if (clean.isNotEmpty()) {
                        onAddTask(clean)
                        newTaskInput = ""
                    }
                },
                enabled = newTaskInput.isNotBlank(),
                modifier = Modifier.testTag("add_task_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }

        if (tasks.isEmpty()) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (isUz) {
                        "Hozircha vazifalar yo'q. Yuqorida yangi vazifa qo'shing yoki 🎙 Eslatma / SI javobidagi vazifalarni 1 bosishda saqlang."
                    } else {
                        "No tasks yet. Add one above or save checkboxes directly from 🎙 Voice Notes & AI replies."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(14.dp)
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tasks.forEach { task ->
                    Surface(
                        color = if (task.isDone) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleTask(task.id) }
                            .testTag("smart_task_row_${task.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (task.isDone) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = if (task.isDone) "Done" else "Pending",
                                tint = if (task.isDone) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    style = if (task.isDone) {
                                        MaterialTheme.typography.bodyMedium.copy(
                                            textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough
                                        )
                                    } else {
                                        MaterialTheme.typography.bodyMedium
                                    },
                                    color = if (task.isDone) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                if (task.dueAt > 0L && !task.isDone) {
                                    val overdue = com.phoneagent.app.data.TaskReminderHelper.isOverdue(task)
                                    Text(
                                        text = "⏰ " + com.phoneagent.app.data.TaskReminderHelper
                                            .formatDueLabel(task.dueAt, isUz = isUz) +
                                            if (overdue) (if (isUz) " • muddati o'tdi" else " • overdue") else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (overdue) MaterialTheme.colorScheme.error
                                        else MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.testTag("task_due_label_${task.id}")
                                    )
                                }
                            }
                            if (!task.isDone) {
                                ReminderBox {
                                    IconButton(
                                        onClick = { reminderMenuTaskId = task.id },
                                        modifier = Modifier
                                            .size(28.dp)
                                            .testTag("task_reminder_button_${task.id}")
                                    ) {
                                        Icon(
                                            imageVector = if (task.dueAt > 0L) Icons.Default.NotificationsActive
                                            else Icons.Default.Notifications,
                                            contentDescription = if (isUz) "Eslatma" else "Reminder",
                                            tint = if (task.dueAt > 0L) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    DropdownMenu(
                                        expanded = reminderMenuTaskId == task.id,
                                        onDismissRequest = { reminderMenuTaskId = null }
                                    ) {
                                        val presets = listOf(
                                            com.phoneagent.app.data.ReminderPreset.IN_1_HOUR to
                                                (if (isUz) "⏱ 1 soatdan keyin" else "⏱ In 1 hour"),
                                            com.phoneagent.app.data.ReminderPreset.TONIGHT_20 to
                                                (if (isUz) "🌙 Bugun kechqurun 20:00" else "🌙 Tonight 20:00"),
                                            com.phoneagent.app.data.ReminderPreset.TOMORROW_09 to
                                                (if (isUz) "🌅 Ertaga 09:00" else "🌅 Tomorrow 09:00")
                                        )
                                        presets.forEach { (preset, label) ->
                                            DropdownMenuItem(
                                                text = { Text(label) },
                                                onClick = {
                                                    reminderMenuTaskId = null
                                                    onSetReminder(
                                                        task.id,
                                                        com.phoneagent.app.data.TaskReminderHelper.computePresetDue(preset)
                                                    )
                                                },
                                                modifier = Modifier.testTag("reminder_${preset.name}_${task.id}")
                                            )
                                        }
                                        val pickerContext = androidx.compose.ui.platform.LocalContext.current
                                        DropdownMenuItem(
                                            text = { Text(if (isUz) "📅 Sana va vaqtni tanlash…" else "📅 Pick date & time…") },
                                            onClick = {
                                                reminderMenuTaskId = null
                                                val now = java.util.Calendar.getInstance()
                                                android.app.DatePickerDialog(
                                                    pickerContext,
                                                    { _, y, m, d ->
                                                        android.app.TimePickerDialog(
                                                            pickerContext,
                                                            { _, h, min ->
                                                                onSetReminder(
                                                                    task.id,
                                                                    com.phoneagent.app.data.TaskReminderHelper
                                                                        .computeCustomDue(y, m, d, h, min)
                                                                )
                                                            },
                                                            now.get(java.util.Calendar.HOUR_OF_DAY),
                                                            now.get(java.util.Calendar.MINUTE),
                                                            true
                                                        ).show()
                                                    },
                                                    now.get(java.util.Calendar.YEAR),
                                                    now.get(java.util.Calendar.MONTH),
                                                    now.get(java.util.Calendar.DAY_OF_MONTH)
                                                ).apply { datePicker.minDate = System.currentTimeMillis() - 1000L }.show()
                                            },
                                            modifier = Modifier.testTag("reminder_custom_${task.id}")
                                        )
                                        if (task.dueAt > 0L) {
                                            DropdownMenuItem(
                                                text = { Text(if (isUz) "🚫 Eslatmani olib tashlash" else "🚫 Remove reminder") },
                                                onClick = {
                                                    reminderMenuTaskId = null
                                                    onSetReminder(task.id, 0L)
                                                },
                                                modifier = Modifier.testTag("reminder_clear_${task.id}")
                                            )
                                        }
                                    }
                                }
                            }
                            IconButton(
                                onClick = { onDeleteTask(task.id) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = if (isUz) "O'chirish" else "Delete",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

internal fun copyToDeviceClipboard(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("PhoneAgent AI", text))
    }
}

internal fun shareTextWithIntent(context: Context, text: String, chooserTitle: String) {
    runCatching {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}

@Composable
internal fun DateDividerPill(
    label: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.Center
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
            )
        }
    }
}

internal fun launchEntityActionIntent(
    context: Context,
    action: com.phoneagent.app.data.MessageEntityAction
) {
    runCatching {
        val intent = when (action.kind) {
            com.phoneagent.app.data.EntityActionKind.CALL -> Intent(
                Intent.ACTION_DIAL,
                android.net.Uri.parse("tel:${action.value}")
            )
            com.phoneagent.app.data.EntityActionKind.EMAIL -> Intent(
                Intent.ACTION_SENDTO,
                android.net.Uri.parse("mailto:${action.value}")
            )
            com.phoneagent.app.data.EntityActionKind.CALENDAR -> Intent(Intent.ACTION_INSERT).apply {
                data = android.provider.CalendarContract.Events.CONTENT_URI
                putExtra(android.provider.CalendarContract.Events.TITLE, action.value)
            }
            com.phoneagent.app.data.EntityActionKind.OPEN_URL -> Intent(
                Intent.ACTION_VIEW,
                android.net.Uri.parse(action.value)
            )
        }.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
