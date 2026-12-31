package com.phoneagent.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.AssistantTone
import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.data.PersonalizationHelpers
import com.phoneagent.app.ui.MainViewModel

/**
 * 1-Minute First-Run Quick Setup Wizard (v5.2).
 * Shown only on fresh unconfigured installs (never interrupts upgraded users who already have an API key
 * or local model), always skippable, and reopenable anytime from the Setup tab.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QuickSetupWizardDialog(
    vm: MainViewModel,
    onOpenPermissionsTab: () -> Unit,
    onFinish: () -> Unit
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val isUz = settings.language == "uz"

    var step by remember { mutableIntStateOf(0) } // 0: Language & Tone, 1: AI Engine & Key, 2: Ready
    var apiKeyDraft by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }

    Dialog(
        onDismissRequest = onFinish,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .testTag("quick_setup_wizard_dialog")
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isUz) "🚀 Tezkor boshlash (${step + 1}/3)" else "🚀 Quick Setup (${step + 1}/3)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onFinish,
                        modifier = Modifier.testTag("wizard_skip_button")
                    ) {
                        Text(if (isUz) "O'tkazib yuborish" else "Skip")
                    }
                }

                LinearProgressIndicator(
                    progress = { (step + 1) / 3f },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )

                HorizontalDivider()

                when (step) {
                    0 -> {
                        Text(
                            text = if (isUz) "1. Til va javob uslubini tanlang" else "1. Choose language & response tone",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isUz) "PhoneAgent AI siz bilan tanlangan tilda va uslubda suhbatlashadi."
                            else "PhoneAgent AI will chat and reply in your preferred language and tone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.language == "uz",
                                onClick = { vm.updateSettings { it.copy(language = "uz") } },
                                label = { Text("🇺🇿 O'zbekcha") }
                            )
                            FilterChip(
                                selected = settings.language == "en",
                                onClick = { vm.updateSettings { it.copy(language = "en") } },
                                label = { Text("🇺🇸 English") }
                            )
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
                                    onClick = { vm.updateSettings { it.copy(assistantTone = tone) } },
                                    label = { Text(PersonalizationHelpers.toneLabel(tone, isUz)) }
                                )
                            }
                        }
                    }

                    1 -> {
                        Text(
                            text = if (isUz) "2. AI dvigatelini ulang" else "2. Connect your AI engine",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isUz) "Eng oson yo'l — bepul Google Gemini API kalitini kiritish. Yoki keyinroq Lokal oflayn model yuklab olishingiz mumkin."
                            else "Fastest start: paste a free Google Gemini API key, or choose Local Offline mode and download a model later.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.aiMode != AiMode.LOCAL && settings.cloudProvider == CloudProviderType.GEMINI,
                                onClick = {
                                    vm.updateSettings {
                                        it.copy(
                                            aiMode = AiMode.CLOUD_API,
                                            cloudProvider = CloudProviderType.GEMINI,
                                            cloudModelName = "gemini-2.5-flash"
                                        )
                                    }
                                },
                                label = { Text("Gemini (Tavsiya)") }
                            )
                            FilterChip(
                                selected = settings.aiMode != AiMode.LOCAL && settings.cloudProvider == CloudProviderType.OPENAI_COMPATIBLE,
                                onClick = {
                                    vm.updateSettings {
                                        it.copy(
                                            aiMode = AiMode.CLOUD_API,
                                            cloudProvider = CloudProviderType.OPENAI_COMPATIBLE
                                        )
                                    }
                                },
                                label = { Text("OpenAI / Router") }
                            )
                            FilterChip(
                                selected = settings.aiMode == AiMode.LOCAL,
                                onClick = { vm.updateSettings { it.copy(aiMode = AiMode.LOCAL) } },
                                label = { Text(if (isUz) "Lokal" else "Local") }
                            )
                        }

                        if (settings.aiMode != AiMode.LOCAL) {
                            OutlinedTextField(
                                value = apiKeyDraft,
                                onValueChange = { key ->
                                    apiKeyDraft = key
                                    vm.updateSettings { it.copy(apiKey = key.trim()) }
                                },
                                label = { Text(if (isUz) "API Kalit (AES-256 shifrlanadi)" else "API Key (AES-256 encrypted)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("wizard_api_key_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    val url = if (settings.cloudProvider == CloudProviderType.GEMINI) {
                                        "https://aistudio.google.com/app/apikey"
                                    } else {
                                        "https://openrouter.ai/keys"
                                    }
                                    runCatching {
                                        context.startActivity(
                                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                }
                            ) {
                                Text(
                                    if (isUz) "🔑 Bepul API kalit olish" else "🔑 Get Free API Key"
                                )
                            }
                        } else {
                            Text(
                                text = if (isUz) "Sozlamalar → AI & API → Lokal Model bo'limidan 1 bosishda Qwen 2.5 (.task) yuklab olishingiz mumkin."
                                else "Download Qwen 2.5 (.task) in 1 tap from Settings → AI & API → Local Model.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    else -> {
                        Text(
                            text = if (isUz) "3. Hammasi tayyor! 🎉" else "3. You're all set! 🎉",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isUz) {
                                "• Suhbatlashish, tarjima, rasm/PDF tahlil va ovozli suhbat darhol ishlaydi.\n" +
                                    "• Telefon ekranini avtomatik boshqarish va 🩺 Tizim tekshiruvi uchun \"Sozlash\" bo'limiga o'tishingiz mumkin."
                            } else {
                                "• Chat, translation, photo/PDF analysis, and voice mode work right away.\n" +
                                    "• Visit the \"Setup\" tab anytime for phone automation permissions and 🩺 System Health Check."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                onFinish()
                                onOpenPermissionsTab()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isUz) "🩺 Ruxsatlar va Tizim tekshiruvini ochish" else "🩺 Open Setup & Health Check")
                        }
                    }
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (step > 0) {
                        OutlinedButton(onClick = { step-- }) {
                            Text(if (isUz) "Orqaga" else "Back")
                        }
                        Spacer(Modifier.width(8.dp))
                    }
                    if (step < 2) {
                        Button(
                            onClick = { step++ },
                            modifier = Modifier.testTag("wizard_next_button")
                        ) {
                            Text(if (isUz) "Keyingi →" else "Next →")
                        }
                    } else {
                        Button(
                            onClick = onFinish,
                            modifier = Modifier.testTag("wizard_finish_button")
                        ) {
                            Text(if (isUz) "Boshlash 🚀" else "Start 🚀")
                        }
                    }
                }
            }
        }
    }
}
