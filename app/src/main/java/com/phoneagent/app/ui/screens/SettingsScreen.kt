package com.phoneagent.app.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.data.StorageHygieneManager
import com.phoneagent.app.data.SttEngine
import com.phoneagent.app.data.ThemeMode
import com.phoneagent.app.data.TtsEngine
import com.phoneagent.app.data.VisionMode
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.ui.MainViewModel
import com.phoneagent.app.voice.CloudTtsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(vm: MainViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()
    val isUz = settings.language == "uz"

    val isTestingApi by vm.isTestingApi.collectAsState()
    val apiTestStatus by vm.apiTestStatus.collectAsState()
    val isFetchingModels by vm.isFetchingModels.collectAsState()
    val availableModels by vm.availableModels.collectAsState()
    val modelsFetchStatus by vm.modelsFetchStatus.collectAsState()
    val usageStats by vm.usageStats.collectAsState()
    val threadUsageStats by vm.threadUsageStats.collectAsState()
    val chatThreads by vm.chatThreads.collectAsState()
    val isCheckingUpdate by vm.isCheckingUpdate.collectAsState()
    val updateCheckResult by vm.updateCheckResult.collectAsState()
    val updateCheckError by vm.updateCheckError.collectAsState()
    val isLocalLoaded by vm.isLocalModelLoaded.collectAsState()
    val localTokPerSec by vm.localTokensPerSec.collectAsState()

    var showApiKey by remember { mutableStateOf(false) }
    var showFallbackApiKey by remember { mutableStateOf(false) }
    var showFallbackSection by remember { mutableStateOf(settings.fallbackEnabled) }
    var isImportingModel by remember { mutableStateOf(false) }
    var modelImportFeedback by remember { mutableStateOf<String?>(null) }
    var newProtectedPkg by remember { mutableStateOf("") }

    var showAdvancedTiming by rememberSaveable { mutableStateOf(false) }
    var showProtectedAppsList by rememberSaveable { mutableStateOf(false) }
    var showLocalSlmSection by rememberSaveable { mutableStateOf(false) }
    var selectedCategory by rememberSaveable { mutableIntStateOf(0) }
    var storageSummary by remember { mutableStateOf(StorageHygieneManager.inspectStorage(context)) }
    var cleanupFeedback by remember { mutableStateOf<String?>(null) }
    var fullBackupFeedback by remember { mutableStateOf<String?>(null) }

    val (usedRamMb, totalRamMb) = remember(isLocalLoaded) { vm.getMemorySummaryMb() }

    var backupPassword by remember { mutableStateOf("") }

    val fullBackupExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (backupPassword.isNotEmpty() &&
            backupPassword.length < com.phoneagent.app.data.BackupCrypto.MIN_PASSWORD_LENGTH
        ) {
            fullBackupFeedback = if (isUz) "✕ Parol kamida 6 belgi bo'lishi kerak" else "✕ Password must be at least 6 characters"
            return@rememberLauncherForActivityResult
        }
        runCatching {
            val payload = vm.exportFullBackupJson(backupPassword)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open output stream")
        }.onSuccess {
            val enc = backupPassword.isNotEmpty()
            fullBackupFeedback = if (isUz) {
                if (enc) "✓ Shifrlangan zaxira saqlandi (AES-256)" else "✓ To'liq zaxira saqlandi (API kalitlarsiz xavfsiz)"
            } else {
                if (enc) "✓ Encrypted backup exported (AES-256)" else "✓ Full backup exported (API keys excluded)"
            }
        }.onFailure { err ->
            fullBackupFeedback = "✕ ${err.message}"
        }
    }

    val fullBackupImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Cannot read backup file")
        }.onSuccess { raw ->
            vm.importFullBackupJson(raw, backupPassword) { res ->
                fullBackupFeedback = res.fold(
                    onSuccess = { it },
                    onFailure = { "✕ ${it.message}" }
                )
            }
        }.onFailure { err ->
            fullBackupFeedback = "✕ ${err.message}"
        }
    }

    val apkInstallState by vm.apkInstallState.collectAsState()
    var apkInstallFeedback by remember { mutableStateOf<String?>(null) }

    val apkFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            apkInstallFeedback = null
            vm.stageAndInstallLocalApk(context, uri) { res ->
                res.onFailure { err ->
                    apkInstallFeedback = if (err.message == "ALLOW_INSTALL_PERMISSION_REQUIRED") {
                        if (isUz) "O'rnatish ruxsatini yoqib, tugmani yana bir bor bosing."
                        else "Enable Install Unknown Apps permission, then tap again."
                    } else {
                        "✕ ${err.message}"
                    }
                }
            }
        }
    }

    val modelFilePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isImportingModel = true
                modelImportFeedback = null
                val importedPath = importModelUriToLocalStorage(context, uri)
                isImportingModel = false
                if (importedPath != null) {
                    vm.updateSettings { it.copy(localModelPath = importedPath) }
                    modelImportFeedback = if (isUz) "✓ Model ulandi: $importedPath"
                    else "✓ Model ready: $importedPath"
                } else {
                    modelImportFeedback = if (isUz) "✕ Faylni o'qib bo'lmadi"
                    else "✕ Could not import selected file"
                }
            }
        }
    }

    val contentScrollState = rememberScrollState()
    LaunchedEffect(selectedCategory) {
        contentScrollState.scrollTo(0)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = if (isUz) "Sozlamalar" else "Settings",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        // Organized Settings Category Bar (pinned at top for instant tab switching)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedCategory == 0,
                onClick = { selectedCategory = 0 },
                label = { Text(if (isUz) "🤖 AI & API" else "🤖 AI & API") },
                modifier = Modifier.testTag("settings_tab_ai")
            )
            FilterChip(
                selected = selectedCategory == 1,
                onClick = { selectedCategory = 1 },
                label = { Text(if (isUz) "🎙 Ovoz & UI" else "🎙 Voice & UI") },
                modifier = Modifier.testTag("settings_tab_voice")
            )
            FilterChip(
                selected = selectedCategory == 2,
                onClick = { selectedCategory = 2 },
                label = { Text(if (isUz) "🛡 Xavfsizlik" else "🛡 Privacy") },
                modifier = Modifier.testTag("settings_tab_privacy")
            )
            FilterChip(
                selected = selectedCategory == 3,
                onClick = {
                    selectedCategory = 3
                    storageSummary = StorageHygieneManager.inspectStorage(context)
                },
                label = { Text(if (isUz) "🧹 Xotira" else "🧹 Storage") },
                modifier = Modifier.testTag("settings_tab_storage")
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(contentScrollState),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
        // SECTION 1: VISION (SET-OF-MARK) & AGENT EXECUTION CONTROLS (Tab 0)
        if (selectedCategory == 0) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.RemoveRedEye,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Vision Ko'zlar va Agent Boshqaruvi" else "Vision Eyes & Agent Execution",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = if (isUz) "Ekran ko'rish rejimi (Set-of-Mark Vision):"
                    else "Screen Observation Mode (Set-of-Mark Vision):",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.visionMode == VisionMode.OFF,
                        onClick = { vm.updateSettings { it.copy(visionMode = VisionMode.OFF) } },
                        label = { Text(if (isUz) "O'chiq (Matn)" else "Off (Text)") },
                        modifier = Modifier.testTag("vision_off_chip")
                    )
                    FilterChip(
                        selected = settings.visionMode == VisionMode.AUTO_FALLBACK,
                        onClick = { vm.updateSettings { it.copy(visionMode = VisionMode.AUTO_FALLBACK) } },
                        label = { Text(if (isUz) "Aqlli Avto" else "Smart Auto") },
                        modifier = Modifier.testTag("vision_auto_chip")
                    )
                    FilterChip(
                        selected = settings.visionMode == VisionMode.ALWAYS,
                        onClick = { vm.updateSettings { it.copy(visionMode = VisionMode.ALWAYS) } },
                        label = { Text(if (isUz) "Har doim Vision" else "Always Vision") },
                        modifier = Modifier.testTag("vision_always_chip")
                    )
                }
                Text(
                    text = when (settings.visionMode) {
                        VisionMode.AUTO_FALLBACK -> if (isUz) {
                            "Oddiy ekranlarda tezkor matn rejimi, qiyin/ikonkali yoki WebView ekranlarda esa avtomatik raqamlangan skrinshot (Set-of-Mark) yoqiladi."
                        } else {
                            "Fast UI-tree by default; automatically captures numbered Set-of-Mark screenshots on WebViews, unlabeled icons, or stuck screens."
                        }
                        VisionMode.ALWAYS -> if (isUz) {
                            "Har bir boshqaruv qadamida raqamlangan skrinshot tahlil qilinadi (eng yuqori aniqlik)."
                        } else {
                            "Captures a numbered Set-of-Mark screenshot on every control step for maximum visual accuracy."
                        }
                        VisionMode.OFF -> if (isUz) {
                            "Faqat matnli UI daraxti ishlatiladi (eng tejamkor va tez)."
                        } else {
                            "Uses only text UI hierarchy (fastest & lowest token usage)."
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                HorizontalDivider()

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (isUz) "Maksimal qadamlar (Max Steps):" else "Max Steps per task:",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalIconButton(
                        onClick = { vm.updateSettings { it.copy(maxSteps = (it.maxSteps - 1).coerceAtLeast(3)) } },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("max_steps_minus")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
                    }
                    Text(
                        text = "${settings.maxSteps}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .padding(horizontal = 12.dp)
                            .testTag("max_steps_value")
                    )
                    FilledTonalIconButton(
                        onClick = { vm.updateSettings { it.copy(maxSteps = (it.maxSteps + 1).coerceAtMost(50)) } },
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("max_steps_plus")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp))
                    }
                }

                Slider(
                    value = settings.maxSteps.toFloat(),
                    onValueChange = { v ->
                        vm.updateSettings { it.copy(maxSteps = v.roundToInt()) }
                    },
                    valueRange = 3f..50f,
                    modifier = Modifier.testTag("max_steps_slider")
                )

                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(8, 15, 25, 40, 50).forEach { preset ->
                        FilterChip(
                            selected = settings.maxSteps == preset,
                            onClick = { vm.updateSettings { it.copy(maxSteps = preset) } },
                            label = { Text("$preset") }
                        )
                    }
                }

                // Collapsible Advanced Timing section
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvancedTiming = !showAdvancedTiming }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUz) "Qo'shimcha tezlik parametrlari (${settings.stepDelayMs} ms)"
                        else "Advanced Timing (${settings.stepDelayMs} ms)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        if (showAdvancedTiming) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                if (showAdvancedTiming) {
                    Text(
                        text = if (isUz) "Qadamlar orasidagi kutish: ${settings.stepDelayMs} ms"
                        else "Delay between steps: ${settings.stepDelayMs} ms",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.stepDelayMs.toFloat(),
                        onValueChange = { v ->
                            val rounded = ((v / 100f).roundToInt() * 100).coerceIn(300, 3000)
                            vm.updateSettings { it.copy(stepDelayMs = rounded) }
                        },
                        valueRange = 300f..3000f
                    )

                    Text(
                        text = if (isUz) "Qotib qolishni aniqlash: ${settings.loopThreshold} ta bir xil ekran"
                        else "Stuck loop threshold: ${settings.loopThreshold} identical screens",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Slider(
                        value = settings.loopThreshold.toFloat(),
                        onValueChange = { v ->
                            vm.updateSettings { it.copy(loopThreshold = v.roundToInt()) }
                        },
                        valueRange = 2f..6f,
                        steps = 3
                    )
                }
            }
        }
        }

        // SECTION 2: APPEARANCE, LANGUAGE, FLOATING BUBBLE & VOICE (Tab 1)
        if (selectedCategory == 1) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Palette,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Ko'rinish, Til va Ovoz" else "Appearance, Language & Voice",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Text(
                    text = if (isUz) "Ilova mavzusi (Theme):" else "App Theme:",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.themeMode == ThemeMode.SYSTEM,
                        onClick = { vm.updateSettings { it.copy(themeMode = ThemeMode.SYSTEM) } },
                        label = { Text(if (isUz) "Avto" else "System") },
                        modifier = Modifier.testTag("theme_system_chip")
                    )
                    FilterChip(
                        selected = settings.themeMode == ThemeMode.LIGHT,
                        onClick = { vm.updateSettings { it.copy(themeMode = ThemeMode.LIGHT) } },
                        label = { Text(if (isUz) "Yorug'" else "Light") },
                        modifier = Modifier.testTag("theme_light_chip")
                    )
                    FilterChip(
                        selected = settings.themeMode == ThemeMode.DARK,
                        onClick = { vm.updateSettings { it.copy(themeMode = ThemeMode.DARK) } },
                        label = { Text(if (isUz) "Tungi" else "Dark") },
                        modifier = Modifier.testTag("theme_dark_chip")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.language == "uz",
                        onClick = { vm.updateSettings { it.copy(language = "uz") } },
                        label = { Text("O'zbekcha (UZ)") }
                    )
                    FilterChip(
                        selected = settings.language == "en",
                        onClick = { vm.updateSettings { it.copy(language = "en") } },
                        label = { Text("English (EN)") }
                    )
                }

                Text(
                    text = if (isUz) "🎭 SI javob uslubi (Tone):" else "🎭 Assistant Tone:",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    com.phoneagent.app.data.AssistantTone.entries.forEach { tone ->
                        FilterChip(
                            selected = settings.assistantTone == tone,
                            onClick = { vm.updateSettings { it.copy(assistantTone = tone) } },
                            label = {
                                Text(
                                    com.phoneagent.app.data.PersonalizationHelpers.toneLabel(tone, isUz),
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            modifier = Modifier.testTag("settings_tone_${tone.name.lowercase()}")
                        )
                    }
                }

                Text(
                    text = if (isUz) "🔤 Chat shrift o'lchami:" else "🔤 Chat Font Size:",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.phoneagent.app.data.ChatFontScale.entries.forEach { scale ->
                        FilterChip(
                            selected = settings.chatFontScale == scale,
                            onClick = { vm.updateSettings { it.copy(chatFontScale = scale) } },
                            label = {
                                Text(com.phoneagent.app.data.PersonalizationHelpers.fontScaleLabel(scale, isUz))
                            },
                            modifier = Modifier.testTag("settings_font_${scale.name.lowercase()}")
                        )
                    }
                }

                HorizontalDivider()

                Text(
                    text = if (isUz) "Ovozni tanish dvigateli (STT 2.0):" else "Speech Recognition Engine (STT 2.0):",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.sttEngine == SttEngine.ANDROID_NATIVE,
                        onClick = { vm.updateSettings { it.copy(sttEngine = SttEngine.ANDROID_NATIVE) } },
                        label = { Text(if (isUz) "Android (Tezkor)" else "Android Native") },
                        modifier = Modifier.testTag("stt_android_chip")
                    )
                    FilterChip(
                        selected = settings.sttEngine == SttEngine.CLOUD_AI_AUDIO,
                        onClick = { vm.updateSettings { it.copy(sttEngine = SttEngine.CLOUD_AI_AUDIO) } },
                        label = { Text(if (isUz) "Cloud AI Audio (Aniq)" else "Cloud AI Audio") },
                        modifier = Modifier.testTag("stt_cloud_chip")
                    )
                }

                if (settings.sttEngine == SttEngine.CLOUD_AI_AUDIO && settings.cloudProvider == CloudProviderType.OPENAI_COMPATIBLE) {
                    OutlinedTextField(
                        value = settings.sttModelName,
                        onValueChange = { m -> vm.updateSettings { it.copy(sttModelName = m.trim()) } },
                        label = { Text(if (isUz) "Whisper STT modeli" else "Whisper STT Model") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("whisper-large-v3-turbo", "whisper-1").forEach { preset ->
                            AssistChip(
                                onClick = { vm.updateSettings { it.copy(sttModelName = preset) } },
                                label = { Text(preset) }
                            )
                        }
                    }
                }

                SettingSwitchRow(
                    title = if (isUz) "Ovozli buyruqni darhol bajarish" else "Auto-Run Voice Commands",
                    subtitle = if (isUz) "Mikrofonga gapirib bo'lishingiz bilan darhol yuboriladi"
                    else "Immediately execute spoken commands without extra tap",
                    checked = settings.autoSendVoice,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(autoSendVoice = checked) }
                    }
                )

                SettingSwitchRow(
                    title = if (isUz) "Natijani ovoz chiqarib o'qish (TTS)" else "Speak Final Result (TTS)",
                    subtitle = if (isUz) "Javoblarni ovoz chiqarib o'qish"
                    else "Read out assistant responses aloud",
                    checked = settings.voiceOutputEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(voiceOutputEnabled = checked) }
                    }
                )

                if (settings.voiceOutputEnabled) {
                    SettingSwitchRow(
                        title = if (isUz) "⚡ Gapma-gap tezkor ovoz (Streaming TTS)" else "⚡ Streaming Sentence TTS",
                        subtitle = if (isUz) "Javob to'liq tugashini kutmasdan birinchi jumladan darhol gapira boshlaydi"
                        else "Start speaking the first completed sentence immediately while reply streams",
                        checked = settings.streamingTtsEnabled,
                        onCheckedChange = { checked ->
                            vm.updateSettings { it.copy(streamingTtsEnabled = checked) }
                        },
                        switchTag = "streaming_tts_switch"
                    )
                }

                Text(
                    text = if (isUz) "Ovoz chiqarish dvigateli (TTS API):" else "Text-to-Speech Engine (TTS API):",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.ttsEngine == TtsEngine.ANDROID_NATIVE,
                        onClick = { vm.updateSettings { it.copy(ttsEngine = TtsEngine.ANDROID_NATIVE) } },
                        label = { Text(if (isUz) "Android (Tezkor)" else "Android Native") },
                        modifier = Modifier.testTag("tts_android_chip")
                    )
                    FilterChip(
                        selected = settings.ttsEngine == TtsEngine.CLOUD_AI,
                        onClick = { vm.updateSettings { it.copy(ttsEngine = TtsEngine.CLOUD_AI) } },
                        label = { Text(if (isUz) "Cloud AI TTS (Tabiiy)" else "Cloud AI TTS") },
                        modifier = Modifier.testTag("tts_cloud_chip")
                    )
                }

                if (settings.ttsEngine == TtsEngine.CLOUD_AI) {
                    val defaultTtsModels = if (settings.cloudProvider == CloudProviderType.GEMINI) {
                        CloudTtsProvider.GEMINI_TTS_MODELS
                    } else {
                        CloudTtsProvider.OPENAI_TTS_MODELS
                    }
                    val ttsModelPresets = ((availableModels?.ttsModels.orEmpty()) + defaultTtsModels)
                        .distinct()
                        .take(8)
                    val ttsVoicePresets = if (settings.cloudProvider == CloudProviderType.GEMINI) {
                        CloudTtsProvider.GEMINI_VOICES
                    } else {
                        CloudTtsProvider.OPENAI_VOICES
                    }

                    OutlinedTextField(
                        value = settings.ttsModelName,
                        onValueChange = { m -> vm.updateSettings { it.copy(ttsModelName = m.trim()) } },
                        label = { Text(if (isUz) "TTS API modeli" else "TTS API Model") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tts_model_input")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ttsModelPresets.forEach { preset ->
                            AssistChip(
                                onClick = { vm.updateSettings { it.copy(ttsModelName = preset) } },
                                label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = settings.ttsVoiceName,
                        onValueChange = { v -> vm.updateSettings { it.copy(ttsVoiceName = v.trim()) } },
                        label = { Text(if (isUz) "TTS ovoz nomi (Voice)" else "TTS Voice Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tts_voice_input")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        ttsVoicePresets.forEach { voice ->
                            FilterChip(
                                selected = settings.ttsVoiceName.equals(voice, ignoreCase = true),
                                onClick = { vm.updateSettings { it.copy(ttsVoiceName = voice) } },
                                label = { Text(voice, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            val sample = if (isUz) {
                                "Salom! Men PhoneAgent AI yordamchingizman."
                            } else {
                                "Hello! I am your PhoneAgent AI assistant."
                            }
                            vm.voiceManager.speak(sample, settings.language)
                        },
                        modifier = Modifier.testTag("tts_test_button")
                    ) {
                        Text(if (isUz) "Ovozni sinab ko'rish" else "Test Voice")
                    }
                }

                val ttsSpeedFmt = String.format(Locale.US, "%.2fx", settings.ttsSpeed)
                Text(
                    text = if (isUz) "Ovoz tezligi (TTS Speed): $ttsSpeedFmt" else "Speech Speed (TTS): $ttsSpeedFmt",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.ttsSpeed,
                    onValueChange = { v ->
                        val rounded = (v * 20f).roundToInt() / 20f
                        vm.updateSettings { it.copy(ttsSpeed = rounded) }
                    },
                    valueRange = 0.75f..1.50f
                )

                SettingSwitchRow(
                    title = if (isUz) "Silkitib uyg'otish (Shake-to-Ask)" else "Shake-to-Ask (Live Voice)",
                    subtitle = if (isUz) "Ilova ochiq paytida telefonni silkitib ovozli Live rejimni yoqish"
                    else "Shake phone while app is open to toggle Live voice mode",
                    checked = settings.shakeToAskEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(shakeToAskEnabled = checked) }
                    },
                    switchTag = "shake_to_ask_switch"
                )

                SettingSwitchRow(
                    title = if (isUz) "📳 Yumshoq tebranish (Haptic Feedback)" else "📳 Tactile Haptic Feedback",
                    subtitle = if (isUz) "Xabar yuborish, mikrofon va xavfsizlik tasdig'ida engil tebranish"
                    else "Subtle vibration cues on send, mic capture, and safety confirmations",
                    checked = settings.hapticFeedbackEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(hapticFeedbackEnabled = checked) }
                    },
                    switchTag = "haptic_feedback_switch"
                )

                SettingSwitchRow(
                    title = if (isUz) "⚡ Tezkor oflayn buyruqlar (0 token)" else "⚡ Instant Offline Commands (0 Token)",
                    subtitle = if (isUz) "Chiroq, ovoz, taymer, budilnik, ilova ochish va kalkulyatorni API'siz bir zumda bajaradi"
                    else "Execute flashlight, volume, timer, alarm, app launch & calculator locally in <10ms",
                    checked = settings.instantLocalCommandsEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(instantLocalCommandsEnabled = checked) }
                    },
                    switchTag = "instant_local_commands_switch"
                )

                HorizontalDivider()

                SettingSwitchRow(
                    title = if (isUz) "Yumaloq suzuvchi yordamchi" else "Floating Round Bubble",
                    subtitle = if (isUz) "Vazifa bajarilayotganda ekranda holat va to'xtatish tugmasini ko'rsatadi"
                    else "Show live task status and stop button in a floating bubble",
                    checked = settings.floatingBubbleEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(floatingBubbleEnabled = checked) }
                        if (!checked) {
                            OverlayHudService.sendAction(context, OverlayHudService.ACTION_DISMISS_OVERLAY)
                        }
                    }
                )

                if (settings.floatingBubbleEnabled) {
                    SettingSwitchRow(
                        title = if (isUz) "Vazifa tugagach avtomatik yashirish" else "Auto-Hide Bubble When Idle",
                        subtitle = if (isUz) "Boshqa ilovalarda ishlayotganingizda yumaloq tugma o'z-o'zidan chiqib qolmaydi"
                        else "Hide automatically after tasks finish so it doesn't reappear in other apps",
                        checked = settings.bubbleOnlyDuringTasks,
                        onCheckedChange = { checked ->
                            vm.updateSettings { it.copy(bubbleOnlyDuringTasks = checked) }
                            if (checked) {
                                OverlayHudService.sendAction(context, OverlayHudService.ACTION_DISMISS_OVERLAY)
                            }
                        },
                        switchTag = "bubble_only_during_tasks_switch"
                    )
                }

                if (Settings.canDrawOverlays(context)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = {
                            OverlayHudService.sendAction(context, OverlayHudService.ACTION_PIN_BUBBLE)
                        }) {
                            Text(if (isUz) "Tugmani ko'rsatish" else "Show Bubble")
                        }
                        OutlinedButton(onClick = {
                            OverlayHudService.sendAction(context, OverlayHudService.ACTION_DISMISS_OVERLAY)
                        }) {
                            Text(if (isUz) "Yashirish" else "Hide")
                        }
                    }
                }
            }
        }
        }

        // SECTION 3: CLOUD AI & LOCAL SLM (Tab 0)
        if (selectedCategory == 0) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isUz) "AI Model va Cloud API" else "AI Model & Cloud API",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CloudProviderType.entries.forEach { provider ->
                        val label = when (provider) {
                            CloudProviderType.GEMINI -> "Google Gemini"
                            CloudProviderType.OPENAI_COMPATIBLE -> "OpenAI / OpenRouter"
                        }
                        FilterChip(
                            selected = settings.cloudProvider == provider,
                            onClick = {
                                vm.clearApiTestStatus()
                                vm.updateSettings { cfg ->
                                    val defaultModel = if (provider == CloudProviderType.GEMINI &&
                                        !cfg.cloudModelName.startsWith("gemini")
                                    ) "gemini-2.5-flash" else cfg.cloudModelName
                                    val defaultTtsModel = when {
                                        provider == CloudProviderType.GEMINI && !cfg.ttsModelName.startsWith("gemini") ->
                                            CloudTtsProvider.DEFAULT_GEMINI_TTS_MODEL
                                        provider == CloudProviderType.OPENAI_COMPATIBLE && cfg.ttsModelName.startsWith("gemini") ->
                                            CloudTtsProvider.DEFAULT_OPENAI_TTS_MODEL
                                        else -> cfg.ttsModelName
                                    }
                                    val defaultTtsVoice = when {
                                        provider == CloudProviderType.GEMINI && cfg.ttsVoiceName in CloudTtsProvider.OPENAI_VOICES ->
                                            CloudTtsProvider.DEFAULT_GEMINI_VOICE
                                        provider == CloudProviderType.OPENAI_COMPATIBLE && cfg.ttsVoiceName in CloudTtsProvider.GEMINI_VOICES ->
                                            CloudTtsProvider.DEFAULT_OPENAI_VOICE
                                        else -> cfg.ttsVoiceName
                                    }
                                    cfg.copy(
                                        cloudProvider = provider,
                                        cloudModelName = defaultModel,
                                        ttsModelName = defaultTtsModel,
                                        ttsVoiceName = defaultTtsVoice
                                    )
                                }
                            },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = settings.apiKey,
                    onValueChange = { newKey ->
                        vm.clearApiTestStatus()
                        vm.updateSettings { it.copy(apiKey = newKey.trim()) }
                    },
                    label = { Text("API Key") },
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle API key visibility"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("api_key_input")
                )

                if (settings.cloudProvider == CloudProviderType.OPENAI_COMPATIBLE) {
                    OutlinedTextField(
                        value = settings.baseUrl,
                        onValueChange = { url ->
                            vm.updateSettings { it.copy(baseUrl = url.trim()) }
                        },
                        label = { Text("Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val endpointPresets = listOf(
                            "OpenRouter" to "https://openrouter.ai/api/v1",
                            "Groq" to "https://api.groq.com/openai/v1",
                            "OpenAI" to "https://api.openai.com/v1",
                            "DeepSeek" to "https://api.deepseek.com/v1"
                        )
                        endpointPresets.forEach { (name, url) ->
                            AssistChip(
                                onClick = { vm.updateSettings { it.copy(baseUrl = url) } },
                                label = { Text(name) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = settings.cloudModelName,
                    onValueChange = { model ->
                        vm.updateSettings { it.copy(cloudModelName = model.trim()) }
                    },
                    label = { Text(if (isUz) "Model nomi" else "Cloud Model Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                val defaultModelPresets = if (settings.cloudProvider == CloudProviderType.GEMINI) {
                    listOf("gemini-2.5-flash", "gemini-2.5-pro", "gemini-2.0-flash")
                } else {
                    listOf(
                        "google/gemini-2.5-flash",
                        "openai/gpt-4o-mini",
                        "llama-3.3-70b-versatile",
                        "deepseek-chat"
                    )
                }
                val modelPresets = ((availableModels?.chatModels.orEmpty().take(10)) + defaultModelPresets)
                    .distinct()
                    .take(12)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    modelPresets.forEach { preset ->
                        FilterChip(
                            selected = settings.cloudModelName == preset,
                            onClick = { vm.updateSettings { it.copy(cloudModelName = preset) } },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }

                OutlinedButton(
                    onClick = { vm.fetchAvailableModels() },
                    enabled = !isFetchingModels && settings.apiKey.isNotBlank(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fetch_models_button")
                ) {
                    if (isFetchingModels) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (isUz) "API'dan modellarni jonli yuklash" else "Fetch Live Models from API")
                }

                modelsFetchStatus?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (msg.startsWith("✓")) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                    )
                }

                SettingSwitchRow(
                    title = if (isUz) "Jonli Streaming Chat (SSE)" else "Streaming Chat (SSE)",
                    subtitle = if (isUz) "Oddiy suhbat javoblari so'zma-so'z tezroq chiqadi"
                    else "Stream conversational replies word-by-word with lower latency",
                    checked = settings.streamingChatEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(streamingChatEnabled = checked) }
                    },
                    switchTag = "streaming_chat_switch"
                )

                SettingSwitchRow(
                    title = if (isUz) "Jonli Internet Qidiruv (Google / Web)" else "Live Web Search & Grounding",
                    subtitle = if (isUz) "Yangiliklar, ob-havo, valyuta kursi va havolalarni real vaqtda internetdan o'qish"
                    else "Enable real-time Google Search grounding, webpage summaries, and live rates",
                    checked = settings.webSearchEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(webSearchEnabled = checked) }
                    },
                    switchTag = "web_search_switch"
                )

                val tempFormatted = String.format(Locale.US, "%.2f", settings.temperature)
                Text(
                    text = "AI Temperature: $tempFormatted",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.temperature,
                    onValueChange = { v ->
                        val rounded = (v * 20f).roundToInt() / 20f
                        vm.updateSettings { it.copy(temperature = rounded) }
                    },
                    valueRange = 0.0f..1.0f
                )

                Button(
                    onClick = { vm.testCloudApiConnection() },
                    enabled = !isTestingApi,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isTestingApi) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (isUz) "API ulanishni tekshirish" else "Test API Connection")
                }

                apiTestStatus?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (msg.startsWith("✓")) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                    )
                }

                HorizontalDivider()

                // Collapsible Multi-API Auto-Fallback section (v3.8)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showFallbackSection = !showFallbackSection }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUz) "Zaxira API profili (Auto-Fallback)"
                        else "Backup API Profile (Auto-Fallback)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        if (showFallbackSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                if (showFallbackSection) {
                    SettingSwitchRow(
                        title = if (isUz) "Limit/xatolikda zaxira API'ga o'tish" else "Auto-Fallback on 429 / Errors",
                        subtitle = if (isUz) "Asosiy API 429/limit yoki server xatosi bersa avtomatik zaxira modelga o'tadi"
                        else "Automatically switch to backup provider on rate limits or server errors",
                        checked = settings.fallbackEnabled,
                        onCheckedChange = { checked ->
                            vm.updateSettings { it.copy(fallbackEnabled = checked) }
                        },
                        switchTag = "fallback_enabled_switch"
                    )

                    if (settings.fallbackEnabled) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CloudProviderType.entries.forEach { provider ->
                                val label = if (provider == CloudProviderType.GEMINI) "Gemini" else "OpenAI / Groq"
                                FilterChip(
                                    selected = settings.fallbackProvider == provider,
                                    onClick = {
                                        vm.updateSettings { cfg ->
                                            val nextModel = if (provider == CloudProviderType.GEMINI) {
                                                "gemini-2.5-flash"
                                            } else {
                                                "llama-3.3-70b-versatile"
                                            }
                                            cfg.copy(fallbackProvider = provider, fallbackModelName = nextModel)
                                        }
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = settings.fallbackApiKey,
                            onValueChange = { k -> vm.updateSettings { it.copy(fallbackApiKey = k.trim()) } },
                            label = { Text(if (isUz) "Zaxira API Key" else "Backup API Key") },
                            visualTransformation = if (showFallbackApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showFallbackApiKey = !showFallbackApiKey }) {
                                    Icon(
                                        if (showFallbackApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle backup API key"
                                    )
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("fallback_api_key_input")
                        )

                        if (settings.fallbackProvider == CloudProviderType.OPENAI_COMPATIBLE) {
                            OutlinedTextField(
                                value = settings.fallbackBaseUrl,
                                onValueChange = { u -> vm.updateSettings { it.copy(fallbackBaseUrl = u.trim()) } },
                                label = { Text(if (isUz) "Zaxira Base URL" else "Backup Base URL") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        OutlinedTextField(
                            value = settings.fallbackModelName,
                            onValueChange = { m -> vm.updateSettings { it.copy(fallbackModelName = m.trim()) } },
                            label = { Text(if (isUz) "Zaxira model nomi" else "Backup Model Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                HorizontalDivider()

                // Collapsible Local SLM section
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showLocalSlmSection = !showLocalSlmSection }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUz) "Local SLM (Oflayn model sozlamalari)"
                        else "Local SLM (On-Device MediaPipe)",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        if (showLocalSlmSection) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                if (showLocalSlmSection) {
                    LocalSlmSection(
                        vm = vm,
                        settings = settings,
                        isUz = isUz,
                        isLocalLoaded = isLocalLoaded,
                        localTokPerSec = localTokPerSec,
                        usedRamMb = usedRamMb,
                        totalRamMb = totalRamMb,
                        isImportingModel = isImportingModel,
                        modelImportFeedback = modelImportFeedback,
                        onPickLocalFile = { modelFilePicker.launch(arrayOf("*/*")) }
                    )
                }
            }
        }
        }

        // SECTION 4: PRIVACY & BANKING SHIELD (Tab 2)
        if (selectedCategory == 2) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Shield, contentDescription = null, tint = Color(0xFF16A34A))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isUz) "Maxfiylik va Xavfsizlik Qalqoni" else "Privacy & Security Guard",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                SettingSwitchRow(
                    title = if (isUz) "Parol, Karta va OTP kodlarni niqoblash" else "Redact Passwords, Cards & OTP Codes",
                    subtitle = if (isUz) "Matnda ham, Vision skrinshotlarda ham parol maydonlari qoraytirib yashiriladi"
                    else "Masks passwords, cards & OTPs in text and blacks out password fields on Vision screenshots",
                    checked = settings.redactSensitiveData,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(redactSensitiveData = checked) }
                    },
                    switchTag = "redact_sensitive_switch"
                )

                SettingSwitchRow(
                    title = if (isUz) "Xavfsizlik tasdig'i (Safety Guardrail)" else "Sensitive Action Confirmation",
                    subtitle = if (isUz) "To'lov, o'chirish va yakuniy xabar yuborishdan oldin tasdiq so'rash"
                    else "Ask Confirm / Cancel before payments, deletions, or sending final messages",
                    checked = settings.safetyConfirmEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(safetyConfirmEnabled = checked) }
                    }
                )

                if (settings.safetyConfirmEnabled) {
                    SettingSwitchRow(
                        title = if (isUz) "Biometrik tasdiq (Barmoq izi / PIN)" else "Biometric Lock on Confirm",
                        subtitle = if (isUz) "Muhim amallarni tasdiqlashda barmoq izi, FaceID yoki ekran kodi so'raladi"
                        else "Require fingerprint, FaceID, or screen PIN before approving sensitive actions",
                        checked = settings.biometricConfirmEnabled,
                        onCheckedChange = { checked ->
                            vm.updateSettings { it.copy(biometricConfirmEnabled = checked) }
                        },
                        switchTag = "biometric_confirm_switch"
                    )
                }

                SettingSwitchRow(
                    title = if (isUz) "🔒 Biometrik ilova qulfi (App Lock)" else "🔒 Biometric App Lock",
                    subtitle = if (isUz) "Ilovani ochganda barmoq izi yoki PIN orqali shaxsiy chatlar va xotirani himoyalaydi"
                    else "Require fingerprint or PIN when opening the app to protect private chats & memory",
                    checked = settings.appLockEnabled,
                    onCheckedChange = { wantEnabled ->
                        if (wantEnabled && !com.phoneagent.app.safety.BiometricAuthHelper.isDeviceAuthAvailable(context)) {
                            android.widget.Toast.makeText(
                                context,
                                if (isUz) "Avval telefon sozlamalaridan ekran qulfi (PIN/Barmoq izi) o'rnating"
                                else "Set up a device screen lock (PIN/Biometric) first",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            com.phoneagent.app.safety.BiometricAuthHelper.authenticate(
                                context = context,
                                title = if (isUz) "Ilova qulfi" else "App Lock",
                                subtitle = if (wantEnabled) {
                                    if (isUz) "Ilova qulfini yoqishni tasdiqlang" else "Confirm enabling App Lock"
                                } else {
                                    if (isUz) "Ilova qulfini o'chirishni tasdiqlang" else "Confirm disabling App Lock"
                                },
                                cancelLabel = if (isUz) "Bekor qilish" else "Cancel",
                                onAuthenticated = {
                                    vm.updateSettings { it.copy(appLockEnabled = wantEnabled) }
                                },
                                onCancelled = {}
                            )
                        }
                    },
                    switchTag = "app_lock_switch"
                )

                SettingSwitchRow(
                    title = if (isUz) "Bank va to'lov ilovalarini himoyalash" else "Protect Banking & Payment Apps",
                    subtitle = if (isUz) "Payme, Click, Uzum Bank kabi ilovalar ochiq bo'lsa agent ruxsatsiz ishlamaydi"
                    else "Pause and require explicit approval whenever a banking/payment app is in foreground",
                    checked = settings.protectBankingApps,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(protectBankingApps = checked) }
                    },
                    switchTag = "protect_banking_switch"
                )

                SettingSwitchRow(
                    title = if (isUz) "📋 Aqlli bufer taklifi" else "📋 Smart Clipboard Suggestions",
                    subtitle = if (isUz) "Ilovaga qaytganingizda nusxalangan matn uchun 1 bosishli Tarjima/Xulosa taklif qiladi (parol va kartalar e'tiborga olinmaydi)"
                    else "Offer 1-tap Translate/Summarize for copied text on app resume (passwords & cards ignored)",
                    checked = settings.smartClipboardEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(smartClipboardEnabled = checked) }
                    },
                    switchTag = "smart_clipboard_switch"
                )

                if (settings.protectBankingApps) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showProtectedAppsList = !showProtectedAppsList }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isUz) "Himoyalangan ilovalar ro'yxati (${settings.protectedPackages.size} ta)"
                            else "Protected Apps List (${settings.protectedPackages.size})",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            if (showProtectedAppsList) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (showProtectedAppsList) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = newProtectedPkg,
                                onValueChange = { newProtectedPkg = it },
                                label = { Text(if (isUz) "Paket nomi (masalan: uz.dida.payme)" else "Package name") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            FilledTonalButton(
                                onClick = {
                                    if (newProtectedPkg.isNotBlank()) {
                                        vm.addProtectedPackage(newProtectedPkg)
                                        newProtectedPkg = ""
                                    }
                                }
                            ) {
                                Text(if (isUz) "Qo'shish" else "Add")
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            settings.protectedPackages.forEach { pkg ->
                                InputChip(
                                    selected = false,
                                    onClick = {},
                                    label = { Text(pkg, style = MaterialTheme.typography.labelSmall) },
                                    trailingIcon = {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Remove $pkg",
                                            modifier = Modifier
                                                .size(15.dp)
                                                .clickable { vm.removeProtectedPackage(pkg) }
                                        )
                                    }
                                )
                            }
                        }

                        TextButton(onClick = { vm.resetProtectedPackages() }) {
                            Text(if (isUz) "Standart bank ilovalarini tiklash" else "Reset default banking apps")
                        }
                    }
                }
            }
        }
        }

        // SECTION 5: STORAGE HYGIENE & API USAGE STATS (Tab 3)
        if (selectedCategory == 3) {
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isUz) "Ilova Xotirasi Nazorati (Auto-Clean)" else "App Storage Hygiene (Auto-Clean)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = if (isUz) {
                        "Ma'lumotlar cheksiz ko'paymasligi uchun avtomatik cheklov faol: " +
                            "maks. ${StorageHygieneManager.DEFAULT_MAX_STORED_MESSAGES} chat, " +
                            "${StorageHygieneManager.DEFAULT_MAX_STORED_LOGS} log, " +
                            "va 10 MB TTS audio kesh."
                    } else {
                        "Automatic caps prevent unbounded growth: " +
                            "max ${StorageHygieneManager.DEFAULT_MAX_STORED_MESSAGES} messages, " +
                            "${StorageHygieneManager.DEFAULT_MAX_STORED_LOGS} logs, " +
                            "and 10 MB LRU TTS audio cache."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = if (isUz) {
                        "Ma'lumotlar bazasi: ${StorageHygieneManager.formatBytes(storageSummary.dbBytes)} • " +
                            "TTS kesh (${storageSummary.ttsCacheFiles} fayl): ${StorageHygieneManager.formatBytes(storageSummary.totalCacheBytes)} • " +
                            "Oflayn modellar: ${StorageHygieneManager.formatBytes(storageSummary.localModelsBytes)}"
                    } else {
                        "Database: ${StorageHygieneManager.formatBytes(storageSummary.dbBytes)} • " +
                            "TTS cache (${storageSummary.ttsCacheFiles} files): ${StorageHygieneManager.formatBytes(storageSummary.totalCacheBytes)} • " +
                            "Local models: ${StorageHygieneManager.formatBytes(storageSummary.localModelsBytes)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium
                )

                SettingSwitchRow(
                    title = if (isUz) "⚡ Aqlli javob keshi (0 ms / 0 token)" else "⚡ Smart Response Cache (0 ms / 0 token)",
                    subtitle = if (isUz) "Takroriy oddiy savol va tarjimalarga keshdan bir zumda javob beradi (jonli narx/ob-havo keshlanmaydi)"
                    else "Answer repeated simple questions & translations instantly from cache (live queries bypassed)",
                    checked = settings.responseCacheEnabled,
                    onCheckedChange = { checked ->
                        vm.updateSettings { it.copy(responseCacheEnabled = checked) }
                    },
                    switchTag = "response_cache_switch"
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = {
                            vm.clearResponseCache()
                            val freed = StorageHygieneManager.clearAllCaches(context)
                            storageSummary = StorageHygieneManager.inspectStorage(context)
                            cleanupFeedback = if (isUz) {
                                "✓ Kesh tozalandi (${StorageHygieneManager.formatBytes(freed)} bo'shatildi)"
                            } else {
                                "✓ Cache cleared (${StorageHygieneManager.formatBytes(freed)} freed)"
                            }
                        },
                        modifier = Modifier.testTag("clear_cache_button")
                    ) {
                        Text(if (isUz) "Keshni tozalash" else "Clear Cache")
                    }
                    OutlinedButton(
                        onClick = {
                            vm.clearLogs()
                            storageSummary = StorageHygieneManager.inspectStorage(context)
                            cleanupFeedback = if (isUz) "✓ Barcha harakat loglari tozalandi"
                            else "✓ Action logs cleared"
                        },
                        modifier = Modifier.testTag("clear_logs_storage_button")
                    ) {
                        Text(if (isUz) "Loglarni tozalash" else "Clear Logs")
                    }
                }

                cleanupFeedback?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF16A34A)
                    )
                }
            }
        }

        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUz) "API Foydalanish Statistikasi" else "API Usage Statistics",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { vm.resetUsageStats() },
                        modifier = Modifier.testTag("reset_usage_button")
                    ) {
                        Text(if (isUz) "Tozalash" else "Reset")
                    }
                }

                val globalCost = com.phoneagent.app.data.UsageCostEstimator.formatUsd(
                    com.phoneagent.app.data.UsageCostEstimator.estimateUsd(usageStats, settings.cloudModelName, settings.aiMode)
                )
                Text(
                    text = if (isUz) {
                        "So'rovlar: ${usageStats.totalRequests} • Jami tokenlar: ${usageStats.totalTokens} (~$globalCost) " +
                            "(Kirish: ${usageStats.promptTokens}, Chiqish: ${usageStats.completionTokens})"
                    } else {
                        "Requests: ${usageStats.totalRequests} • Total tokens: ${usageStats.totalTokens} (~$globalCost) " +
                            "(In: ${usageStats.promptTokens}, Out: ${usageStats.completionTokens})"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = if (isUz) {
                        "Vision chaqiruvlari: ${usageStats.visionCalls} • Cloud TTS: ${usageStats.ttsCalls} • Zaxira qutqaruvlar: ${usageStats.fallbackSaves}"
                    } else {
                        "Vision calls: ${usageStats.visionCalls} • Cloud TTS: ${usageStats.ttsCalls} • Fallback saves: ${usageStats.fallbackSaves}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Text(
                    text = if (isUz) "💰 Token byudjet limiti (ogohlantirish):" else "💰 Token Budget Limit (Alert):",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    com.phoneagent.app.data.UsageCostEstimator.BUDGET_PRESETS_TOKENS.forEach { limitVal ->
                        val chipLabel = if (limitVal == 0L) {
                            if (isUz) "O'chiq" else "Off"
                        } else {
                            com.phoneagent.app.data.ApiUsageStats.formatCompact(limitVal)
                        }
                        FilterChip(
                            selected = settings.tokenBudgetLimit == limitVal,
                            onClick = { vm.updateSettings { it.copy(tokenBudgetLimit = limitVal) } },
                            label = { Text(chipLabel, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("budget_limit_$limitVal")
                        )
                    }
                }
                com.phoneagent.app.data.UsageCostEstimator.evaluateBudget(
                    usageStats.totalTokens,
                    settings.tokenBudgetLimit
                )?.let { b ->
                    androidx.compose.material3.LinearProgressIndicator(
                        progress = { b.ratio },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                val nonEmptyThreadUsage = chatThreads
                    .map { t -> t to (threadUsageStats[t.id] ?: com.phoneagent.app.data.ApiUsageStats()) }
                    .filter { (_, st) -> st.totalRequests > 0L || st.ttsCalls > 0L }
                    .sortedByDescending { (_, st) -> st.totalTokens }

                if (nonEmptyThreadUsage.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = if (isUz) "💬 Suhbatlar bo'yicha sarf:" else "💬 Per-Chat Breakdown:",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    nonEmptyThreadUsage.take(10).forEach { (thread, st) ->
                        val tCost = com.phoneagent.app.data.UsageCostEstimator.formatUsd(
                            com.phoneagent.app.data.UsageCostEstimator.estimateUsd(st, settings.cloudModelName, settings.aiMode)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = (if (thread.isPinned) "📌 " else "") + thread.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isUz) {
                                        "${st.totalRequests} so'rov • ${st.totalTokens} tok (~$tCost) • 👁 ${st.visionCalls} • 🔊 ${st.ttsCalls}"
                                    } else {
                                        "${st.totalRequests} req • ${st.totalTokens} tok (~$tCost) • 👁 ${st.visionCalls} • 🔊 ${st.ttsCalls}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(
                                onClick = { vm.resetThreadUsageStats(thread.id) },
                                modifier = Modifier.testTag("reset_thread_usage_${thread.id}")
                            ) {
                                Text(if (isUz) "0" else "Reset", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }

        // Full Backup & Restore Card (v4.2)
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isUz) "To'liq Zaxira (Backup & Restore)" else "Full Backup & Restore",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isUz) {
                        "Barcha sozlamalar, shaxsiy xotira va makroslarni bitta JSON faylga saqlash yoki tiklash (API kalitlar xavfsizlik uchun eksport qilinmaydi)."
                    } else {
                        "Export or restore settings, personal memories, and macros in a single JSON file (API keys are never exported)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(
                        onClick = { fullBackupExportLauncher.launch("PhoneAgent-Backup.json") },
                        modifier = Modifier.testTag("export_full_backup_button")
                    ) {
                        Text(if (isUz) "Zaxira yaratish" else "Export Backup")
                    }
                    OutlinedButton(
                        onClick = { fullBackupImportLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.testTag("import_full_backup_button")
                    ) {
                        Text(if (isUz) "Tiklash" else "Restore")
                    }
                }
                fullBackupFeedback?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (msg.startsWith("✓")) Color(0xFF16A34A) else MaterialTheme.colorScheme.error
                    )
                }
            }
        }

        // In-App Updates & FileProvider APK Installer Card (v4.8)
        ElevatedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isUz) "Ilova Yangilanishlari va O'rnatish" else "App Updates & Installer",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { vm.checkForAppUpdate("6.2.0") },
                        enabled = !isCheckingUpdate,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("check_updates_button")
                    ) {
                        if (isCheckingUpdate) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(if (isUz) "Tekshirish" else "Check")
                    }
                    OutlinedButton(
                        onClick = {
                            apkFilePicker.launch(arrayOf(com.phoneagent.app.system.InAppApkInstaller.APK_MIME_TYPE))
                        },
                        enabled = apkInstallState !is com.phoneagent.app.system.ApkInstallState.Downloading,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("install_local_apk_button")
                    ) {
                        Text(if (isUz) "APK'dan o'rnatish" else "Install APK")
                    }
                }

                when (val st = apkInstallState) {
                    is com.phoneagent.app.system.ApkInstallState.Downloading -> {
                        val sizeText = if (st.totalBytes > 0L) {
                            "${com.phoneagent.app.data.StorageHygieneManager.formatBytes(st.downloadedBytes)} / ${com.phoneagent.app.data.StorageHygieneManager.formatBytes(st.totalBytes)}"
                        } else {
                            com.phoneagent.app.data.StorageHygieneManager.formatBytes(st.downloadedBytes)
                        }
                        Text(
                            text = if (isUz) "APK yuklanmoqda: $sizeText" else "Downloading APK: $sizeText",
                            style = MaterialTheme.typography.labelSmall
                        )
                        if (st.progress >= 0f) {
                            androidx.compose.material3.LinearProgressIndicator(
                                progress = { st.progress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            androidx.compose.material3.LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                    is com.phoneagent.app.system.ApkInstallState.Ready -> {
                        FilledTonalButton(
                            onClick = {
                                val res = com.phoneagent.app.system.InAppApkInstaller.launchSystemInstaller(context, st.apkFile)
                                res.onFailure { err ->
                                    apkInstallFeedback = if (err.message == "ALLOW_INSTALL_PERMISSION_REQUIRED") {
                                        if (isUz) "O'rnatish ruxsatini yoqib, tugmani yana bir bor bosing."
                                        else "Enable Install Unknown Apps permission, then tap again."
                                    } else {
                                        "✕ ${err.message}"
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isUz) "📦 Tayyor APK'ni o'rnatish" else "📦 Install Ready APK")
                        }
                    }
                    is com.phoneagent.app.system.ApkInstallState.Failed -> {
                        Text(
                            text = "✕ ${st.message}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    com.phoneagent.app.system.ApkInstallState.Idle -> Unit
                }

                apkInstallFeedback?.let { fb ->
                    Text(
                        text = fb,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (fb.startsWith("✕")) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                    )
                }

                updateCheckResult?.let { res ->
                    if (res.isUpdateAvailable) {
                        Text(
                            text = if (isUz) "🎉 Yangi versiya mavjud: v${res.latestVersion} (joriy: v${res.currentVersion})"
                            else "🎉 New version available: v${res.latestVersion} (current: v${res.currentVersion})",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF16A34A),
                            fontWeight = FontWeight.SemiBold
                        )
                        if (res.downloadUrl.isNotBlank()) {
                            val canDirectInstall = com.phoneagent.app.system.InAppApkInstaller.isAllowedApkDownloadUrl(res.downloadUrl)
                            FilledTonalButton(
                                onClick = {
                                    if (canDirectInstall) {
                                        apkInstallFeedback = null
                                        vm.downloadAndInstallUpdateApk(context, res.downloadUrl) { installRes ->
                                            installRes.onFailure { err ->
                                                apkInstallFeedback = if (err.message == "ALLOW_INSTALL_PERMISSION_REQUIRED") {
                                                    if (isUz) "O'rnatish ruxsatini yoqib, tugmani yana bir bor bosing."
                                                    else "Enable Install Unknown Apps permission, then tap again."
                                                } else {
                                                    "✕ ${err.message}"
                                                }
                                            }
                                        }
                                    } else {
                                        runCatching {
                                            val intent = android.content.Intent(
                                                android.content.Intent.ACTION_VIEW,
                                                Uri.parse(res.downloadUrl)
                                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                            context.startActivity(intent)
                                        }
                                    }
                                },
                                enabled = apkInstallState !is com.phoneagent.app.system.ApkInstallState.Downloading
                            ) {
                                Text(
                                    if (canDirectInstall) {
                                        if (isUz) "⬇ Yuklab o'rnatish" else "⬇ Download & Install"
                                    } else {
                                        if (isUz) "Reliz sahifasini ochish" else "Open Release Page"
                                    }
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (isUz) "✓ Eng so'nggi versiya o'rnatilgan (v${res.currentVersion})"
                            else "✓ You are on the latest version (v${res.currentVersion})",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF16A34A)
                        )
                    }
                }

                updateCheckError?.let { err ->
                    Text(
                        text = "✕ $err",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        }

        Text(
            text = "PhoneAgent AI v6.2.0",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        }
    }
}

private suspend fun importModelUriToLocalStorage(context: Context, uri: Uri): String? =
    withContext(Dispatchers.IO) {
        runCatching {
            var fileName = "local_slm_model.task"
            context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) {
                    fileName = cursor.getString(idx) ?: fileName
                }
            }
            val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
            val destFile = File(modelsDir, fileName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext null
            destFile.absolutePath
        }.getOrNull()
    }
