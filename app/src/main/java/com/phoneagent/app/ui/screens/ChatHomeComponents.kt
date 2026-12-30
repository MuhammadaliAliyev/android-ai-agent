package com.phoneagent.app.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RemoveRedEye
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.phoneagent.app.agent.ChatMessage
import com.phoneagent.app.agent.TraceItem
import com.phoneagent.app.data.AgentSettings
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
                    text = if (isUz) "Salom! Men PhoneAgent AI v3.5 yordamchisiman ✦"
                    else "Hello! I'm PhoneAgent AI v3.5 ✦",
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickPromptsSheetContent(
    isUz: Boolean,
    customCommands: List<String>,
    onSelectPrompt: (String) -> Unit,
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
            text = if (isUz) "⚡ Tezkor buyruqlar va shablonlar" else "⚡ Quick Prompts & Shortcuts",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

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

        Spacer(Modifier.height(16.dp))
    }
}

@Composable
internal fun ChatMessageBubble(
    msg: ChatMessage,
    isUz: Boolean,
    isSpeaking: Boolean,
    isCopied: Boolean,
    onCopy: () -> Unit,
    onEditToInput: () -> Unit,
    onSpeak: () -> Unit,
    onRetry: () -> Unit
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

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = align
    ) {
        Surface(
            color = bgColor,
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
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    MarkdownChatText(
                        text = msg.text,
                        textColor = textColor
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                    Spacer(Modifier.weight(1f))

                    IconButton(onClick = onCopy, modifier = Modifier.size(24.dp)) {
                        Icon(
                            imageVector = if (isCopied) Icons.Default.Check else Icons.Default.ContentCopy,
                            contentDescription = "Copy",
                            tint = textColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    if (!msg.isUser) {
                        IconButton(onClick = onSpeak, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = if (isSpeaking) "Stop TTS" else "Speak",
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    } else {
                        IconButton(onClick = onEditToInput, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = if (isUz) "Tahrirlash" else "Edit",
                                tint = textColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        IconButton(onClick = onRetry, modifier = Modifier.size(24.dp)) {
                            Icon(
                                Icons.Default.Refresh,
                                contentDescription = if (isUz) "Qayta" else "Re-run",
                                tint = textColor.copy(alpha = 0.85f),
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

internal fun copyToDeviceClipboard(context: Context, text: String) {
    runCatching {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("PhoneAgent AI", text))
    }
}
