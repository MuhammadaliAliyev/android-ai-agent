package com.phoneagent.app.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.phoneagent.app.control.AgentAccessibilityService
import com.phoneagent.app.data.AiMode
import com.phoneagent.app.data.CloudProviderType
import com.phoneagent.app.overlay.OverlayHudService
import com.phoneagent.app.ui.MainViewModel

@Composable
fun ChatHomeScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    val isRunning by vm.isRunning.collectAsState()
    val trace by vm.trace.collectAsState()
    val lastResult by vm.lastResult.collectAsState()
    var input by remember { mutableStateOf("") }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text("PhoneAgent AI", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiMode.entries.forEach { mode ->
                FilterChip(
                    selected = settings.aiMode == mode,
                    onClick = { vm.setAiMode(mode) },
                    label = { Text(mode.name.replace("_", " ")) }
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        if (lastResult.isNotBlank()) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Text(lastResult, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.height(8.dp))
        }

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(trace) { item ->
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text("Step ${item.step}: ${item.action} [${item.status}]", style = MaterialTheme.typography.labelLarge)
                        Text(item.thought, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Buyruq yozing / Type command...") }
            )
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = {
                vm.voiceManager.startListening(
                    langCode = settings.language,
                    onResult = { recognized -> input = recognized },
                    onError = {}
                )
            }) { Icon(Icons.Default.Mic, contentDescription = "Voice") }

            if (isRunning) {
                Button(onClick = { vm.stopAgent() }, colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)) {
                    Text("STOP")
                }
            } else {
                Button(onClick = {
                    val goal = input
                    input = ""
                    vm.submitGoal(goal)
                }) { Text("Run") }
            }
        }
    }
}

@Composable
fun PermissionsWizardScreen() {
    val context = LocalContext.current
    val accessibilityConnected by AgentAccessibilityService.isConnected.collectAsState()
    val overlayGranted = Settings.canDrawOverlays(context)

    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Permissions & Setup", style = MaterialTheme.typography.headlineSmall)

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("1. Accessibility Service: ${if (accessibilityConnected) "ENABLED" else "DISABLED"}")
                Spacer(Modifier.height(6.dp))
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }) {
                    Text("Open Accessibility Settings")
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("2. Display Over Other Apps (HUD): ${if (overlayGranted) "ENABLED" else "DISABLED"}")
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    }) { Text("Grant Overlay") }
                    if (overlayGranted) {
                        OutlinedButton(onClick = {
                            context.startService(Intent(context, OverlayHudService::class.java))
                        }) { Text("Start HUD") }
                    }
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp)) {
                Text("3. Battery Optimization Exemption")
                Spacer(Modifier.height(6.dp))
                Button(onClick = { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }) {
                    Text("Open Battery Settings")
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    var apiKey by remember(settings.apiKey) { mutableStateOf(settings.apiKey) }
    var modelName by remember(settings.cloudModelName) { mutableStateOf(settings.cloudModelName) }
    var baseUrl by remember(settings.baseUrl) { mutableStateOf(settings.baseUrl) }
    var localPath by remember(settings.localModelPath) { mutableStateOf(settings.localModelPath) }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Models & API Settings", style = MaterialTheme.typography.headlineSmall)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CloudProviderType.entries.forEach { p ->
                FilterChip(
                    selected = settings.cloudProvider == p,
                    onClick = { vm.updateSettings { it.copy(cloudProvider = p) } },
                    label = { Text(p.name) }
                )
            }
        }

        OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("API Key") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = modelName, onValueChange = { modelName = it }, label = { Text("Cloud Model (e.g. gemini-2.5-flash)") }, modifier = Modifier.fillMaxWidth())
        if (settings.cloudProvider == CloudProviderType.OPENAI_COMPATIBLE) {
            OutlinedTextField(value = baseUrl, onValueChange = { baseUrl = it }, label = { Text("Base URL") }, modifier = Modifier.fillMaxWidth())
        }
        OutlinedTextField(value = localPath, onValueChange = { localPath = it }, label = { Text("Local SLM Path (.task / .bin)") }, modifier = Modifier.fillMaxWidth())

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Safety Confirmation", modifier = Modifier.weight(1f))
            Switch(checked = settings.safetyConfirmEnabled, onCheckedChange = { checked -> vm.updateSettings { it.copy(safetyConfirmEnabled = checked) } })
        }

        Button(onClick = {
            vm.updateSettings {
                it.copy(apiKey = apiKey.trim(), cloudModelName = modelName.trim(), baseUrl = baseUrl.trim(), localModelPath = localPath.trim())
            }
        }, modifier = Modifier.fillMaxWidth()) {
            Text("Save Settings")
        }
    }
}

@Composable
fun ActionLogsScreen(vm: MainViewModel) {
    val logs by vm.logs.collectAsState()
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Action Logs", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { vm.clearLogs() }) { Text("Clear") }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(logs) { log ->
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp)) {
                        Text("${log.userGoal} (Step ${log.stepNumber})", style = MaterialTheme.typography.labelLarge)
                        Text("${log.action} -> ${log.status}", style = MaterialTheme.typography.bodySmall)
                        Text(log.thought, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}
