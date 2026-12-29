package com.phoneagent.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.phoneagent.app.agent.WorkflowDraft
import com.phoneagent.app.data.SavedWorkflowEntity
import com.phoneagent.app.data.WorkflowCodec
import com.phoneagent.app.ui.MainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class WorkflowDialogState(
    val editing: SavedWorkflowEntity? = null,
    val initialName: String = "",
    val initialGoal: String = "",
    val initialStepsJson: String = "[]",
    val initialUseMacroReplay: Boolean = true,
    val initialScheduleType: String = SavedWorkflowEntity.SCHEDULE_NONE,
    val initialHour: Int = 9,
    val initialMinute: Int = 0,
    val initialIntervalHours: Int = 24,
    val fromDraft: Boolean = false
)

@Composable
fun WorkflowsScreen(
    vm: MainViewModel,
    onRunWorkflow: (SavedWorkflowEntity) -> Unit = {}
) {
    val context = LocalContext.current
    val settings by vm.settings.collectAsState()
    val isUz = settings.language == "uz"
    val workflows by vm.workflows.collectAsState()
    val draft by vm.lastWorkflowDraft.collectAsState()
    val isRunning by vm.isRunning.collectAsState()

    var dialogState by remember { mutableStateOf<WorkflowDialogState?>(null) }
    var deleteCandidate by remember { mutableStateOf<SavedWorkflowEntity?>(null) }
    var paramPromptCandidate by remember { mutableStateOf<SavedWorkflowEntity?>(null) }
    var backupFeedback by remember { mutableStateOf<String?>(null) }
    val dateFmt = remember { SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val payload = vm.exportWorkflowsJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
            } ?: error("Cannot open output stream")
        }.onSuccess {
            backupFeedback = if (isUz) "✓ ${workflows.size} ta ssenariy eksport qilindi"
            else "✓ Exported ${workflows.size} workflows"
        }.onFailure { err ->
            backupFeedback = "✕ ${err.message}"
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("Cannot read file")
        }.onSuccess { raw ->
            vm.importWorkflowsJson(raw) { res ->
                backupFeedback = res.fold(
                    onSuccess = { count ->
                        if (isUz) "✓ $count ta yangi ssenariy import qilindi"
                        else "✓ Imported $count new workflows"
                    },
                    onFailure = { err -> "✕ ${err.message}" }
                )
            }
        }.onFailure { err ->
            backupFeedback = "✕ ${err.message}"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isUz) "Ssenariylar va Makroslar" else "Workflows & Macros",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isUz) {
                        "Tezkor takroriy vazifalar va jadval"
                    } else {
                        "Saved routines & scheduled automation"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.testTag("import_workflows_button")
            ) {
                Icon(
                    Icons.Default.FileDownload,
                    contentDescription = if (isUz) "JSON import" else "Import JSON"
                )
            }
            IconButton(
                onClick = { exportLauncher.launch("phoneagent_workflows.json") },
                enabled = workflows.isNotEmpty(),
                modifier = Modifier.testTag("export_workflows_button")
            ) {
                Icon(
                    Icons.Default.FileUpload,
                    contentDescription = if (isUz) "JSON eksport" else "Export JSON"
                )
            }
            FilledTonalIconButton(
                onClick = { dialogState = WorkflowDialogState() },
                modifier = Modifier.testTag("add_workflow_button")
            ) {
                Icon(
                    Icons.Default.Add,
                    contentDescription = if (isUz) "Yangi ssenariy" else "New workflow"
                )
            }
        }

        backupFeedback?.let { fb ->
            Spacer(Modifier.height(6.dp))
            Text(
                text = fb,
                style = MaterialTheme.typography.bodySmall,
                color = if (fb.startsWith("✓")) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
            )
        }

        Spacer(Modifier.height(12.dp))

        draft?.let { currentDraft ->
            DraftSaveCard(
                draft = currentDraft,
                isUz = isUz,
                onSave = {
                    dialogState = WorkflowDialogState(
                        initialName = currentDraft.goal.take(32),
                        initialGoal = currentDraft.goal,
                        initialStepsJson = WorkflowCodec.encodeSteps(currentDraft.steps),
                        initialUseMacroReplay = currentDraft.steps.isNotEmpty(),
                        fromDraft = true
                    )
                },
                onDismiss = { vm.dismissWorkflowDraft() }
            )
            Spacer(Modifier.height(12.dp))
        }

        if (workflows.isEmpty()) {
            EmptyWorkflowsView(
                isUz = isUz,
                onPickTemplate = { name, goal, scheduleType, hour, minute ->
                    vm.saveWorkflow(
                        name = name,
                        goal = goal,
                        scheduleType = scheduleType,
                        scheduleHour = hour,
                        scheduleMinute = minute
                    )
                },
                onCreateCustom = { dialogState = WorkflowDialogState() }
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(workflows, key = { it.id }) { workflow ->
                    WorkflowCard(
                        workflow = workflow,
                        isUz = isUz,
                        isBusy = isRunning,
                        dateFmt = dateFmt,
                        onRun = {
                            val vars = WorkflowCodec.extractTemplateVariables(workflow.goal, workflow.stepsJson)
                            if (vars.isNotEmpty()) {
                                paramPromptCandidate = workflow
                            } else {
                                onRunWorkflow(workflow)
                            }
                        },
                        onToggleEnabled = { enabled -> vm.toggleWorkflowEnabled(workflow, enabled) },
                        onEdit = {
                            dialogState = WorkflowDialogState(
                                editing = workflow,
                                initialName = workflow.name,
                                initialGoal = workflow.goal,
                                initialStepsJson = workflow.stepsJson,
                                initialUseMacroReplay = workflow.useMacroReplay,
                                initialScheduleType = workflow.scheduleType,
                                initialHour = workflow.scheduleHour,
                                initialMinute = workflow.scheduleMinute,
                                initialIntervalHours = workflow.intervalHours
                            )
                        },
                        onDelete = { deleteCandidate = workflow }
                    )
                }
            }
        }
    }

    paramPromptCandidate?.let { wf ->
        val vars = remember(wf.id, wf.goal, wf.stepsJson) {
            WorkflowCodec.extractTemplateVariables(wf.goal, wf.stepsJson)
        }
        var values by remember(wf.id) { mutableStateOf(vars.associateWith { "" }) }
        AlertDialog(
            onDismissRequest = { paramPromptCandidate = null },
            title = {
                Text(if (isUz) "Parametrlarni kiriting" else "Fill Macro Parameters")
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = wf.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    vars.forEach { key ->
                        OutlinedTextField(
                            value = values[key].orEmpty(),
                            onValueChange = { v -> values = values + (key to v) },
                            label = { Text("{$key}") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val resolved = WorkflowCodec.resolveWorkflowWithVariables(wf, values)
                        paramPromptCandidate = null
                        onRunWorkflow(resolved)
                    },
                    enabled = vars.all { !values[it].isNullOrBlank() }
                ) {
                    Text(if (isUz) "Ishga tushirish" else "Run")
                }
            },
            dismissButton = {
                TextButton(onClick = { paramPromptCandidate = null }) {
                    Text(if (isUz) "Bekor qilish" else "Cancel")
                }
            }
        )
    }

    dialogState?.let { state ->
        WorkflowEditorDialog(
            state = state,
            isUz = isUz,
            onDismiss = { dialogState = null },
            onConfirm = { name, goal, useMacro, schedType, hour, minute, intervalHours ->
                val editing = state.editing
                when {
                    editing != null -> vm.updateWorkflow(
                        editing.copy(
                            name = name,
                            goal = goal,
                            useMacroReplay = useMacro,
                            scheduleType = schedType,
                            scheduleHour = hour,
                            scheduleMinute = minute,
                            intervalHours = intervalHours
                        )
                    )
                    state.fromDraft -> vm.saveLastTaskAsWorkflow(
                        name = name,
                        useMacroReplay = useMacro,
                        scheduleType = schedType,
                        scheduleHour = hour,
                        scheduleMinute = minute,
                        intervalHours = intervalHours
                    )
                    else -> vm.saveWorkflow(
                        name = name,
                        goal = goal,
                        stepsJson = state.initialStepsJson,
                        useMacroReplay = useMacro,
                        scheduleType = schedType,
                        scheduleHour = hour,
                        scheduleMinute = minute,
                        intervalHours = intervalHours
                    )
                }
                dialogState = null
            }
        )
    }

    deleteCandidate?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            title = { Text(if (isUz) "Ssenariyni o'chirish?" else "Delete workflow?") },
            text = {
                Text(
                    if (isUz) "'${target.name}' va uning jadvali o'chiriladi."
                    else "'${target.name}' and its schedule will be removed."
                )
            },
            confirmButton = {
                Button(onClick = {
                    vm.deleteWorkflow(target.id)
                    deleteCandidate = null
                }) {
                    Text(if (isUz) "O'chirish" else "Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text(if (isUz) "Bekor" else "Cancel")
                }
            }
        )
    }
}

@Composable
private fun DraftSaveCard(
    draft: WorkflowDraft,
    isUz: Boolean,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("save_draft_card")
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.Bolt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = if (isUz) {
                        "So'nggi vazifa yozib olindi (${draft.steps.size} qadam)"
                    } else {
                        "Last task recorded (${draft.steps.size} steps)"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = draft.goal,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onSave) {
                    Text(if (isUz) "Makro sifatida saqlash" else "Save as macro")
                }
                TextButton(onClick = onDismiss) {
                    Text(if (isUz) "Yopish" else "Dismiss")
                }
            }
        }
    }
}

@Composable
private fun WorkflowCard(
    workflow: SavedWorkflowEntity,
    isUz: Boolean,
    isBusy: Boolean,
    dateFmt: SimpleDateFormat,
    onRun: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val stepCount = remember(workflow.stepsJson) { WorkflowCodec.decodeSteps(workflow.stepsJson).size }
    val scheduleText = formatScheduleLabel(workflow, isUz)
    val isScheduled = workflow.scheduleType != SavedWorkflowEntity.SCHEDULE_NONE

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("workflow_card_${workflow.id}")
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = workflow.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Icon(
                                    imageVector = if (isScheduled) Icons.Default.Schedule else Icons.Default.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = scheduleText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = if (workflow.useMacroReplay && stepCount > 0) {
                                    if (isUz) "$stepCount qadam makro" else "$stepCount-step macro"
                                } else {
                                    if (isUz) "AI rejim" else "AI goal"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                if (isScheduled) {
                    Switch(
                        checked = workflow.isEnabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("workflow_toggle_${workflow.id}")
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                text = workflow.goal,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Spacer(Modifier.height(6.dp))
            Text(
                text = buildString {
                    append(if (isUz) "Ishga tushirildi: ${workflow.runCount} marta" else "Runs: ${workflow.runCount}")
                    if (workflow.lastRunAt > 0L) {
                        append(" • ")
                        append(dateFmt.format(Date(workflow.lastRunAt)))
                    }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(
                    onClick = onRun,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("workflow_run_${workflow.id}")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (isUz) "Ishga tushirish" else "Run now")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Default.Edit,
                        contentDescription = if (isUz) "Tahrirlash" else "Edit"
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Default.DeleteOutline,
                        contentDescription = if (isUz) "O'chirish" else "Delete",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyWorkflowsView(
    isUz: Boolean,
    onPickTemplate: (name: String, goal: String, scheduleType: String, hour: Int, minute: Int) -> Unit,
    onCreateCustom: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Default.Bolt,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = if (isUz) "Hali ssenariylar yo'q" else "No saved workflows yet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = if (isUz) {
                "Tezkor shablonlardan birini qo'shing yoki yangi jadval yarating."
            } else {
                "Add a starter routine below or create your own schedule."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))

        val templates = if (isUz) {
            listOf(
                Triple("Tungi rejim", "Ovozni pasaytir va soat 07:00 ga budilnik qo'y", Triple(SavedWorkflowEntity.SCHEDULE_DAILY, 23, 0)),
                Triple("Tonggi tekshiruv", "Bugungi ob-havo va yangiliklar haqida qisqacha ma'lumot ber", Triple(SavedWorkflowEntity.SCHEDULE_DAILY, 8, 0)),
                Triple("Fonar + Sozlamalar", "Wi-Fi sozlamalarini och", Triple(SavedWorkflowEntity.SCHEDULE_NONE, 9, 0))
            )
        } else {
            listOf(
                Triple("Night Routine", "Lower volume and set an alarm for 07:00", Triple(SavedWorkflowEntity.SCHEDULE_DAILY, 23, 0)),
                Triple("Morning Brief", "Give me a quick friendly morning greeting and productivity tip", Triple(SavedWorkflowEntity.SCHEDULE_DAILY, 8, 0)),
                Triple("Open Wi-Fi", "Open Wi-Fi settings panel", Triple(SavedWorkflowEntity.SCHEDULE_NONE, 9, 0))
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            templates.forEach { (title, goal, sched) ->
                Card(
                    onClick = { onPickTemplate(title, goal, sched.first, sched.second, sched.third) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                goal,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            Icons.Default.Add,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        OutlinedButton(onClick = onCreateCustom) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(if (isUz) "Yangi ssenariy yaratish" else "Create custom workflow")
        }
    }
}

@Composable
private fun WorkflowEditorDialog(
    state: WorkflowDialogState,
    isUz: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (
        name: String,
        goal: String,
        useMacroReplay: Boolean,
        scheduleType: String,
        hour: Int,
        minute: Int,
        intervalHours: Int
    ) -> Unit
) {
    var name by remember { mutableStateOf(state.initialName) }
    var goal by remember { mutableStateOf(state.initialGoal) }
    var useMacro by remember { mutableStateOf(state.initialUseMacroReplay) }
    var scheduleType by remember { mutableStateOf(state.initialScheduleType) }
    var hour by remember { mutableIntStateOf(state.initialHour) }
    var minute by remember { mutableIntStateOf(state.initialMinute) }
    var intervalHours by remember { mutableIntStateOf(state.initialIntervalHours) }

    val stepCount = remember(state.initialStepsJson) {
        WorkflowCodec.decodeSteps(state.initialStepsJson).size
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (state.editing != null) {
                    if (isUz) "Ssenariyni tahrirlash" else "Edit workflow"
                } else {
                    if (isUz) "Yangi ssenariy" else "New workflow"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(if (isUz) "Nomi" else "Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workflow_name_input")
                )
                OutlinedTextField(
                    value = goal,
                    onValueChange = { goal = it },
                    label = { Text(if (isUz) "Buyruq / Maqsad" else "Command / Goal") },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !state.fromDraft,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workflow_goal_input")
                )

                if (stepCount > 0) {
                    SettingSwitchRow(
                        title = if (isUz) "Makro qayta ijro ($stepCount qadam)" else "Macro replay ($stepCount steps)",
                        subtitle = if (isUz) {
                            "AI chaqiruvisiz tez bajarish; xato bo'lsa AI'ga o'tadi"
                        } else {
                            "Replay directly without LLM; falls back to AI if screen changed"
                        },
                        checked = useMacro,
                        onCheckedChange = { useMacro = it }
                    )
                }

                Text(
                    text = if (isUz) "Jadval (WorkManager)" else "Schedule (WorkManager)",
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
                        selected = scheduleType == SavedWorkflowEntity.SCHEDULE_NONE,
                        onClick = { scheduleType = SavedWorkflowEntity.SCHEDULE_NONE },
                        label = { Text(if (isUz) "Qo'lda" else "Manual") }
                    )
                    FilterChip(
                        selected = scheduleType == SavedWorkflowEntity.SCHEDULE_DAILY,
                        onClick = { scheduleType = SavedWorkflowEntity.SCHEDULE_DAILY },
                        label = { Text(if (isUz) "Har kuni" else "Daily") },
                        modifier = Modifier.testTag("schedule_daily_chip")
                    )
                    FilterChip(
                        selected = scheduleType == SavedWorkflowEntity.SCHEDULE_INTERVAL,
                        onClick = { scheduleType = SavedWorkflowEntity.SCHEDULE_INTERVAL },
                        label = { Text(if (isUz) "Interval" else "Interval") }
                    )
                }

                if (scheduleType == SavedWorkflowEntity.SCHEDULE_DAILY) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        StepperPill(
                            label = if (isUz) "Soat" else "Hour",
                            value = "%02d".format(hour),
                            onMinus = { hour = (hour + 23) % 24 },
                            onPlus = { hour = (hour + 1) % 24 }
                        )
                        StepperPill(
                            label = if (isUz) "Daqiqa" else "Min",
                            value = "%02d".format(minute),
                            onMinus = { minute = (minute + 55) % 60 },
                            onPlus = { minute = (minute + 5) % 60 }
                        )
                    }
                } else if (scheduleType == SavedWorkflowEntity.SCHEDULE_INTERVAL) {
                    StepperPill(
                        label = if (isUz) "Har necha soat" else "Every (hours)",
                        value = "${intervalHours}h",
                        onMinus = { intervalHours = (intervalHours - 1).coerceAtLeast(1) },
                        onPlus = { intervalHours = (intervalHours + 1).coerceAtMost(168) }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = name.trim().ifEmpty { goal.trim().take(32) }
                    val cleanGoal = goal.trim()
                    if (cleanName.isNotEmpty() && cleanGoal.isNotEmpty()) {
                        onConfirm(cleanName, cleanGoal, useMacro, scheduleType, hour, minute, intervalHours)
                    }
                },
                enabled = goal.isNotBlank() || state.fromDraft,
                modifier = Modifier.testTag("workflow_save_confirm")
            ) {
                Text(if (isUz) "Saqlash" else "Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isUz) "Bekor" else "Cancel")
            }
        }
    )
}

@Composable
private fun StepperPill(
    label: String,
    value: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        ) {
            Box(Modifier.padding(start = 4.dp)) {
                Text(label, style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onMinus) { Text("−") }
            Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onPlus) { Text("+") }
        }
    }
}

private fun formatScheduleLabel(w: SavedWorkflowEntity, isUz: Boolean): String = when (w.scheduleType) {
    SavedWorkflowEntity.SCHEDULE_DAILY -> {
        val t = "%02d:%02d".format(w.scheduleHour, w.scheduleMinute)
        if (isUz) "Har kuni $t" else "Daily $t"
    }
    SavedWorkflowEntity.SCHEDULE_INTERVAL -> {
        if (isUz) "Har ${w.intervalHours} soat" else "Every ${w.intervalHours}h"
    }
    else -> if (isUz) "Qo'lda" else "Manual"
}
