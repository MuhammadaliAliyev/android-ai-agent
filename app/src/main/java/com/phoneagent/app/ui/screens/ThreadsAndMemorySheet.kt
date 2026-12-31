package com.phoneagent.app.ui.screens

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.ApiUsageStats
import com.phoneagent.app.data.ChatThread
import com.phoneagent.app.data.UsageCostEstimator
import com.phoneagent.app.data.UserMemoryFact

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThreadsAndMemorySheetContent(
    isUz: Boolean,
    threads: List<ChatThread>,
    activeThreadId: Long,
    memories: List<UserMemoryFact>,
    threadUsageStats: Map<Long, ApiUsageStats> = emptyMap(),
    modelName: String = "gemini-2.5-flash",
    aiMode: AiMode = AiMode.CLOUD_API,
    hasActiveMessages: Boolean = false,
    onSelectThread: (Long) -> Unit,
    onCreateThread: () -> Unit,
    onRenameThread: (Long, String) -> Unit = { _, _ -> },
    onDeleteThread: (Long) -> Unit,
    onResetThreadUsage: (Long) -> Unit = {},
    onTogglePinThread: (Long) -> Unit = {},
    onUpdateThreadPersona: (Long, String) -> Unit = { _, _ -> },
    onExportActiveChatCopy: () -> Unit = {},
    onExportActiveChatShare: () -> Unit = {},
    onAddMemory: (String, String) -> Unit,
    onDeleteMemory: (Long) -> Unit,
    onRunScreenQa: () -> Unit
) {
    var selectedSection by remember { mutableIntStateOf(0) }
    var newFactText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("general") }
    var renamingThreadId by remember { mutableStateOf<Long?>(null) }
    var renameDraft by remember { mutableStateOf("") }
    var editingPersonaThreadId by remember { mutableStateOf<Long?>(null) }
    var personaDraft by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isUz) "Suhbatlar va Shaxsiy Xotira" else "Chats & Personal Memory",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            FilledTonalButton(
                onClick = onRunScreenQa,
                modifier = Modifier.testTag("screen_qa_button")
            ) {
                Icon(Icons.Default.RemoveRedEye, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isUz) "Ekranga qara" else "Screen Q&A")
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedSection == 0,
                onClick = { selectedSection = 0 },
                label = { Text(if (isUz) "💬 Suhbatlar (${threads.size})" else "💬 Chats (${threads.size})") },
                modifier = Modifier.testTag("sheet_threads_tab")
            )
            FilterChip(
                selected = selectedSection == 1,
                onClick = { selectedSection = 1 },
                label = { Text(if (isUz) "🧠 Xotira (${memories.size})" else "🧠 Memory (${memories.size})") },
                modifier = Modifier.testTag("sheet_memory_tab")
            )
        }

        HorizontalDivider()

        if (selectedSection == 0) {
            Button(
                onClick = onCreateThread,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("new_thread_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isUz) "Yangi suhbat boshlash" else "Start New Chat")
            }

            if (hasActiveMessages) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportActiveChatCopy,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isUz) "Chatni nusxalash" else "Copy Chat", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onExportActiveChatShare,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isUz) "Ulashish" else "Share Chat", maxLines = 1)
                    }
                }
            }

            threads.forEach { thread ->
                val isSelected = thread.id == activeThreadId
                val isRenaming = renamingThreadId == thread.id
                val isEditingPersona = editingPersonaThreadId == thread.id
                val stats = threadUsageStats[thread.id] ?: ApiUsageStats()
                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isRenaming && !isEditingPersona) { onSelectThread(thread.id) }
                ) {
                    if (isRenaming) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = renameDraft,
                                onValueChange = { renameDraft = it },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(6.dp))
                            IconButton(
                                onClick = {
                                    if (renameDraft.isNotBlank()) {
                                        onRenameThread(thread.id, renameDraft.trim())
                                    }
                                    renamingThreadId = null
                                }
                            ) {
                                Icon(Icons.Default.Check, contentDescription = if (isUz) "Saqlash" else "Save")
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = (if (thread.isPinned) "📌 " else "") + thread.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isSelected) {
                                        Text(
                                            text = if (isUz) "Faol suhbat" else "Active chat",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (thread.customPersona.isNotBlank()) {
                                        Text(
                                            text = "🎭 ${thread.customPersona}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.tertiary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (stats.totalRequests > 0L || stats.ttsCalls > 0L) {
                                        val tok = ApiUsageStats.formatCompact(stats.totalTokens)
                                        val costStr = UsageCostEstimator.formatUsd(
                                            UsageCostEstimator.estimateUsd(stats, modelName, aiMode)
                                        )
                                        val extras = buildString {
                                            if (stats.visionCalls > 0L) append(" • 👁 ${stats.visionCalls}")
                                            if (stats.ttsCalls > 0L) append(" • 🔊 ${stats.ttsCalls}")
                                        }
                                        Text(
                                            text = if (isUz) {
                                                "📊 ${stats.totalRequests} so'rov • $tok tok (~$costStr)$extras"
                                            } else {
                                                "📊 ${stats.totalRequests} req • $tok tok (~$costStr)$extras"
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onTogglePinThread(thread.id) },
                                    modifier = Modifier
                                        .size(30.dp)
                                        .testTag("pin_thread_${thread.id}")
                                ) {
                                    Icon(
                                        Icons.Default.PushPin,
                                        contentDescription = if (thread.isPinned) {
                                            if (isUz) "Qadashni olish" else "Unpin"
                                        } else {
                                            if (isUz) "Yuqoriga qadash" else "Pin chat"
                                        },
                                        tint = if (thread.isPinned) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                androidx.compose.material3.TextButton(
                                    onClick = {
                                        if (isEditingPersona) {
                                            editingPersonaThreadId = null
                                        } else {
                                            editingPersonaThreadId = thread.id
                                            personaDraft = thread.customPersona
                                        }
                                    },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                                    modifier = Modifier.testTag("persona_thread_${thread.id}")
                                ) {
                                    Text("🎭", style = MaterialTheme.typography.labelMedium)
                                }
                                IconButton(
                                    onClick = {
                                        renamingThreadId = thread.id
                                        renameDraft = thread.title
                                    },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = if (isUz) "Nomini o'zgartirish" else "Rename",
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                if (threads.size > 1) {
                                    IconButton(
                                        onClick = { onDeleteThread(thread.id) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = if (isUz) "O'chirish" else "Delete",
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }

                            if (isEditingPersona) {
                                HorizontalDivider()
                                Text(
                                    text = if (isUz) "🎭 Ushbu suhbat uchun maxsus rol:" else "🎭 Custom Role for This Chat:",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    UsageCostEstimator.PERSONA_PRESETS.forEach { preset ->
                                        FilterChip(
                                            selected = personaDraft.trim() == preset.instruction,
                                            onClick = {
                                                personaDraft = preset.instruction
                                                onUpdateThreadPersona(thread.id, preset.instruction)
                                            },
                                            label = { Text(preset.label(isUz), style = MaterialTheme.typography.labelSmall) }
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = personaDraft,
                                    onValueChange = { personaDraft = it.take(320) },
                                    label = {
                                        Text(if (isUz) "Yoki o'z rolingizni yozing (ixtiyoriy)" else "Or write a custom role (optional)")
                                    },
                                    maxLines = 2,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    if (stats.totalRequests > 0L) {
                                        androidx.compose.material3.TextButton(
                                            onClick = { onResetThreadUsage(thread.id) }
                                        ) {
                                            Text(if (isUz) "Sarfni 0 ga tushirish" else "Reset Usage")
                                        }
                                        Spacer(Modifier.weight(1f))
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            onUpdateThreadPersona(thread.id, personaDraft)
                                            editingPersonaThreadId = null
                                        }
                                    ) {
                                        Text(if (isUz) "Saqlash" else "Save")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Text(
                text = if (isUz) {
                    "Shaxsiy xotiraga saqlangan faktlar AES-256 bilan shifrlanadi va barcha suhbatlarda agentga avtomatik eslatiladi."
                } else {
                    "Saved personal facts are AES-256 encrypted and automatically included as context for the assistant."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            OutlinedTextField(
                value = newFactText,
                onValueChange = { newFactText = it },
                label = {
                    Text(
                        if (isUz) "Masalan: Onamning Telegram kontakti — ..."
                        else "e.g., My preferred language is Uzbek"
                    )
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("memory_fact_input")
            )

            val categories = listOf(
                "general" to if (isUz) "Umumiy" else "General",
                "contacts" to if (isUz) "Kontakt" else "Contacts",
                "preferences" to if (isUz) "Odatlar" else "Preferences",
                "work" to if (isUz) "Ish" else "Work"
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEach { (key, label) ->
                    FilterChip(
                        selected = selectedCategory == key,
                        onClick = { selectedCategory = key },
                        label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                    )
                }
            }

            Button(
                onClick = {
                    if (newFactText.isNotBlank()) {
                        onAddMemory(newFactText.trim(), selectedCategory)
                        newFactText = ""
                    }
                },
                enabled = newFactText.isNotBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_memory_button")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isUz) "Xotiraga saqlash" else "Save to Memory")
            }

            if (memories.isEmpty()) {
                Text(
                    text = if (isUz) "Hozircha shaxsiy xotira bo'sh." else "No saved memories yet.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                memories.forEach { item ->
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = item.category.uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = item.fact,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            IconButton(
                                onClick = { onDeleteMemory(item.id) },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Default.DeleteOutline,
                                    contentDescription = if (isUz) "O'chirish" else "Delete",
                                    modifier = Modifier.size(17.dp)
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
