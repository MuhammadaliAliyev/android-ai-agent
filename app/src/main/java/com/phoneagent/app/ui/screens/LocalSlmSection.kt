package com.phoneagent.app.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phoneagent.app.data.AgentSettings
import com.phoneagent.app.data.LocalDelegate
import com.phoneagent.app.llm.LocalModelCatalog
import com.phoneagent.app.llm.ModelDownloadState
import com.phoneagent.app.llm.RamFit
import com.phoneagent.app.ui.MainViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun LocalSlmSection(
    vm: MainViewModel,
    settings: AgentSettings,
    isUz: Boolean,
    isLocalLoaded: Boolean,
    localTokPerSec: Float,
    usedRamMb: Long,
    totalRamMb: Long,
    isImportingModel: Boolean,
    modelImportFeedback: String?,
    onPickLocalFile: () -> Unit
) {
    val context = LocalContext.current
    val loadedName by vm.loadedLocalModelName.collectAsState()
    val activeBackend by vm.localActiveBackend.collectAsState()
    val downloadState by vm.modelDownloadState.collectAsState()
    val downloadedModels by vm.downloadedLocalModels.collectAsState()

    var customUrl by remember { mutableStateOf("") }

    LaunchedEffect(downloadState) {
        val completed = downloadState as? ModelDownloadState.Completed ?: return@LaunchedEffect
        if (settings.localModelPath.isBlank()) {
            vm.updateSettings { it.copy(localModelPath = completed.localPath) }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // RAM + loaded backend status
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Memory,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = buildString {
                            if (totalRamMb > 0) append("RAM: $usedRamMb / $totalRamMb MB")
                            else append(if (isUz) "Lokal SLM dvigateli" else "Local SLM Engine")
                            if (localTokPerSec > 0f) {
                                append(" • ")
                                append(String.format(Locale.US, "%.1f tok/s", localTokPerSec))
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = if (isLocalLoaded) {
                        if (isUz) "Yuklangan: ${loadedName ?: "model"} • Backend: $activeBackend"
                        else "Loaded: ${loadedName ?: "model"} • Backend: $activeBackend"
                    } else {
                        if (isUz) "MediaPipe 0.10.35 • Model kutish holatida"
                        else "MediaPipe 0.10.35 • Model idle (unloaded)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Delegate selector (AUTO / CPU / GPU)
        Text(
            text = if (isUz) "Hisoblash dvigateli (Delegate)" else "Compute Delegate",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = settings.localDelegate == LocalDelegate.AUTO,
                onClick = { vm.updateSettings { it.copy(localDelegate = LocalDelegate.AUTO) } },
                label = { Text("Auto") },
                modifier = Modifier.testTag("delegate_auto_chip")
            )
            FilterChip(
                selected = settings.localDelegate == LocalDelegate.CPU,
                onClick = { vm.updateSettings { it.copy(localDelegate = LocalDelegate.CPU) } },
                label = { Text("CPU") },
                modifier = Modifier.testTag("delegate_cpu_chip")
            )
            FilterChip(
                selected = settings.localDelegate == LocalDelegate.GPU,
                onClick = { vm.updateSettings { it.copy(localDelegate = LocalDelegate.GPU) } },
                label = { Text("GPU") },
                modifier = Modifier.testTag("delegate_gpu_chip")
            )
        }

        // Idle Auto-Unload slider
        Text(
            text = if (settings.localIdleUnloadMinutes <= 0) {
                if (isUz) "Avto RAM bo'shatish: O'chiq" else "Idle Auto-Unload: Off"
            } else {
                if (isUz) "Avto RAM bo'shatish: ${settings.localIdleUnloadMinutes} daqiqa"
                else "Idle Auto-Unload: ${settings.localIdleUnloadMinutes} min"
            },
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.testTag("idle_unload_label")
        )
        Slider(
            value = settings.localIdleUnloadMinutes.toFloat(),
            onValueChange = { v ->
                vm.updateSettings { it.copy(localIdleUnloadMinutes = v.roundToInt().coerceIn(0, 15)) }
            },
            valueRange = 0f..15f,
            steps = 14
        )

        // Manual model path + file picker + unload
        OutlinedTextField(
            value = settings.localModelPath,
            onValueChange = { path ->
                vm.updateSettings { it.copy(localModelPath = path.trim()) }
            },
            label = { Text(if (isUz) "Model fayl manzili (.task / .bin)" else "Local Model Path (.task / .bin)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(
                onClick = onPickLocalFile,
                enabled = !isImportingModel
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    if (isImportingModel) (if (isUz) "Yuklanmoqda..." else "Importing...")
                    else (if (isUz) "Fayl tanlash" else "Pick Model File")
                )
            }

            if (isLocalLoaded) {
                OutlinedButton(onClick = { vm.unloadLocalModel() }) {
                    Text(if (isUz) "RAM bo'shatish" else "Unload RAM")
                }
            }
        }

        modelImportFeedback?.let { fb ->
            Text(fb, style = MaterialTheme.typography.bodySmall)
        }

        // Max context tokens
        Text(
            text = "Max Context Tokens: ${settings.localMaxTokens}",
            style = MaterialTheme.typography.bodyMedium
        )
        Slider(
            value = settings.localMaxTokens.toFloat(),
            onValueChange = { v ->
                val rounded = ((v / 128f).roundToInt() * 128).coerceIn(256, 2048)
                vm.updateSettings { it.copy(localMaxTokens = rounded) }
            },
            valueRange = 256f..2048f
        )

        // Direct URL Download Manager
        Text(
            text = if (isUz) "Model yuklovchi (Download Manager)" else "Model Download Manager",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold
        )
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = customUrl,
                onValueChange = { customUrl = it },
                placeholder = { Text("https://...model.task") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("custom_model_url_input")
            )
            FilledTonalButton(
                onClick = { vm.downloadLocalModel("custom", customUrl) },
                enabled = customUrl.isNotBlank() && downloadState !is ModelDownloadState.Downloading,
                modifier = Modifier.testTag("download_custom_model_button")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }

        when (val st = downloadState) {
            is ModelDownloadState.Downloading -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${st.fileName} • ${LocalModelCatalog.formatBytes(st.downloadedBytes)}" +
                                    if (st.totalBytes > 0L) " / ${LocalModelCatalog.formatBytes(st.totalBytes)}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            IconButton(
                                onClick = { vm.cancelModelDownload() },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Cancel", modifier = Modifier.size(16.dp))
                            }
                        }
                        if (st.progress >= 0f) {
                            LinearProgressIndicator(progress = { st.progress }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
            is ModelDownloadState.Completed -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (isUz) "Yuklandi (${LocalModelCatalog.formatBytes(st.sizeBytes)})"
                        else "Downloaded (${LocalModelCatalog.formatBytes(st.sizeBytes)})",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF16A34A),
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { vm.clearModelDownloadStatus() }) { Text("OK") }
                }
            }
            is ModelDownloadState.Failed -> {
                Text(
                    text = "✕ ${st.message}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }
            is ModelDownloadState.Cancelled -> {
                Text(
                    text = if (isUz) "Yuklash bekor qilindi" else "Download cancelled",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            ModelDownloadState.Idle -> Unit
        }

        // Downloaded models list
        if (downloadedModels.isNotEmpty()) {
            Text(
                text = if (isUz) "Yuklangan modellar (${downloadedModels.size})"
                else "Downloaded Models (${downloadedModels.size})",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            downloadedModels.forEach { file ->
                val isSelected = settings.localModelPath == file.absolutePath
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                file.fileName,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                LocalModelCatalog.formatBytes(file.sizeBytes),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!isSelected) {
                            TextButton(onClick = { vm.updateSettings { it.copy(localModelPath = file.absolutePath) } }) {
                                Text(if (isUz) "Tanlash" else "Use")
                            }
                        } else {
                            Text(
                                text = "✓",
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 8.dp)
                            )
                        }
                        IconButton(
                            onClick = { vm.deleteDownloadedModel(file.absolutePath) },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(
                                Icons.Default.DeleteOutline,
                                contentDescription = if (isUz) "O'chirish" else "Delete",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Recommended catalog
        Text(
            text = if (isUz) "Tavsiya etilgan modellar katalogi" else "Recommended Model Catalog",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold
        )
        LocalModelCatalog.models.forEach { model ->
            val fit = LocalModelCatalog.evaluateRamFit(totalRamMb, model.minRamMb)
            val fitColor = when (fit) {
                RamFit.OK -> Color(0xFF16A34A)
                RamFit.TIGHT -> Color(0xFFD97706)
                RamFit.LOW -> Color(0xFFDC2626)
            }
            val fitText = when (fit) {
                RamFit.OK -> if (isUz) "RAM mos" else "RAM OK"
                RamFit.TIGHT -> if (isUz) "Chegarada" else "Tight RAM"
                RamFit.LOW -> if (isUz) "RAM kam" else "Low RAM"
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("catalog_model_${model.id}")
            ) {
                Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            model.name,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            color = fitColor.copy(alpha = 0.15f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = fitText,
                                color = fitColor,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isUz) model.descriptionUz else model.descriptionEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "~${model.sizeMb} MB • min ${model.minRamMb / 1024} GB RAM",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        if (model.downloadUrl.isNotBlank() && !model.requiresManualUrl) {
                            FilledTonalButton(
                                onClick = {
                                    vm.downloadLocalModel(
                                        modelId = model.id,
                                        url = model.downloadUrl,
                                        fileName = model.fileName
                                    )
                                },
                                enabled = downloadState !is ModelDownloadState.Downloading,
                                modifier = Modifier.testTag("download_catalog_${model.id}")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isUz) "Yuklash" else "Download")
                            }
                        } else if (model.infoUrl.isNotBlank()) {
                            TextButton(onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(model.infoUrl))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            }) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isUz) "Yuklash sahifasi" else "Get model")
                            }
                        }
                    }
                }
            }
        }
    }
}
