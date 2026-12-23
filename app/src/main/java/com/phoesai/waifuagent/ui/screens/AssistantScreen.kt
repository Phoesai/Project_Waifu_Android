package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.data.db.SubtaskEntity
import com.phoesai.waifuagent.data.db.TaskEntity
import com.phoesai.waifuagent.data.memory.DbResult
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.data.reminders.ReminderScheduler
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.ChoiceChip
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType
import com.phoesai.waifuagent.ui.theme.withBurmeseLineHeight
import kotlinx.coroutines.launch

private val TaskStatuses = listOf(
    "INBOX" to Color(0xFF22D3EE),
    "PLANNED" to Color(0xFF60A5FA),
    "IN_PROGRESS" to WaifuPalette.Warning,
    "BLOCKED" to WaifuPalette.Danger,
    "COMPLETED" to WaifuPalette.Success,
    "CANCELLED" to WaifuPalette.TextSecondary,
    "ARCHIVED" to WaifuPalette.TextSecondary,
)

private val Priorities = listOf("HIGH", "MEDIUM", "LOW")

@Composable
fun AssistantScreen(
    repository: WaifuRepository,
    reminderScheduler: ReminderScheduler,
    settings: AppSettings,
    persona: WaifuPersona,
    modifier: Modifier = Modifier,
) {
    var showReminders by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoiceChip(label = "Tasks", selected = !showReminders, onClick = { showReminders = false })
                ChoiceChip(label = "Reminders", selected = showReminders, onClick = { showReminders = true })
            }
            Text(
                text = if (showReminders) {
                    "Reminders notify you from this app. Alarms and timers open in the Clock app."
                } else {
                    "Tasks and subtasks, stored on this phone."
                },
                style = WaifuType.Caption,
                color = WaifuPalette.TextSecondary,
            )
        }
        if (showReminders) {
            RemindersSection(repository, reminderScheduler, settings, persona, Modifier.weight(1f))
        } else {
            TasksSection(repository, Modifier.weight(1f))
        }
    }
}

@Composable
private fun TasksSection(
    repository: WaifuRepository,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val colors = LocalWaifuColors.current

    var statusFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var newTaskTitle by rememberSaveable { mutableStateOf("") }
    var newTaskPriority by rememberSaveable { mutableStateOf("MEDIUM") }
    var newTaskDue by rememberSaveable { mutableStateOf("") }
    var expandedTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    val tasks by remember(statusFilter) {
        repository.observeTasks(statusFilter)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val allSubtasks by repository.observeAllSubtasks()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        errorBanner?.let { msg ->
            GlassPanel(tint = GlassTint.CRIMSON, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, style = WaifuType.Caption, color = WaifuPalette.DangerText, modifier = Modifier.weight(1f))
                    TextButton(onClick = { errorBanner = null }) { Text("Dismiss") }
                }
            }
        }

        // Quick-add task card
        GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newTaskTitle,
                    onValueChange = { newTaskTitle = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = {
                        Text("Quick-add task (EN or မြန်မာ)…", style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
                    },
                    textStyle = WaifuType.Body.withBurmeseLineHeight(newTaskTitle),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.chipBorder,
                        unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                        focusedTextColor = WaifuPalette.TextPrimary,
                        unfocusedTextColor = WaifuPalette.TextPrimary,
                    ),
                )
                IconButton(
                    modifier = Modifier.size(MinTouchTarget),
                    enabled = newTaskTitle.isNotBlank(),
                    onClick = {
                        val title = newTaskTitle
                        val priority = newTaskPriority
                        val due = newTaskDue
                        newTaskTitle = ""
                        newTaskDue = ""
                        scope.launch {
                            val res = repository.createTask(
                                title = title,
                                priority = priority,
                                assignedPersona = null,
                                dueDate = due,
                            )
                            if (res is DbResult.Failure) errorBanner = res.message
                        }
                    },
                ) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = "Add task",
                        tint = if (newTaskTitle.isNotBlank()) colors.primary else WaifuPalette.TextSecondary.copy(alpha = 0.4f),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Priorities.forEach { prio ->
                    ChoiceChip(label = prio, selected = newTaskPriority == prio, onClick = { newTaskPriority = prio })
                }
            }
        }

        // Status filter chips
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ChoiceChip(label = "ALL", selected = statusFilter == null, onClick = { statusFilter = null })
            TaskStatuses.forEach { (status, dot) ->
                ChoiceChip(
                    label = status,
                    selected = statusFilter == status,
                    onClick = { statusFilter = status },
                    dot = dot,
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            if (tasks.isEmpty()) {
                item(key = "empty-tasks") {
                    GlassPanel {
                        Text("No tasks in this view yet.", style = WaifuType.Body, color = WaifuPalette.TextSecondary)
                    }
                }
            } else {
                items(tasks, key = { it.id }) { task ->
                    val subtasks = allSubtasks.filter { it.taskId == task.id }
                    TaskCard(
                        task = task,
                        subtasks = subtasks,
                        expanded = expandedTaskId == task.id,
                        onToggleExpand = {
                            expandedTaskId = if (expandedTaskId == task.id) null else task.id
                        },
                        onChangeStatus = { nextStatus ->
                            scope.launch {
                                val res = repository.updateTaskStatus(task.id, nextStatus)
                                if (res is DbResult.Failure) errorBanner = res.message
                            }
                        },
                        onAddSubtask = { subTitle ->
                            scope.launch {
                                val res = repository.addSubtask(task.id, subTitle, subtasks.size)
                                if (res is DbResult.Failure) errorBanner = res.message
                            }
                        },
                        onToggleSubtask = { subId, checked ->
                            scope.launch {
                                val res = repository.toggleSubtask(subId, checked)
                                if (res is DbResult.Failure) errorBanner = res.message
                            }
                        },
                        onDeleteTask = { deletingTask = task },
                    )
                }
            }
        }
    }

    deletingTask?.let { task ->
        val promptText = "Soft-deletes \"${task.title}\" and its subtasks from local Room DB."
        AlertDialog(
            onDismissRequest = { deletingTask = null },
            title = { Text("Delete task?") },
            text = { Text(promptText, style = WaifuType.Body.withBurmeseLineHeight(promptText)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingTask = null
                        scope.launch {
                            val res = repository.softDeleteTask(task.id)
                            if (res is DbResult.Failure) errorBanner = res.message
                        }
                    },
                ) { Text("Delete", color = WaifuPalette.DangerText) }
            },
            dismissButton = { TextButton(onClick = { deletingTask = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun TaskCard(
    task: TaskEntity,
    subtasks: List<SubtaskEntity>,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onChangeStatus: (String) -> Unit,
    onAddSubtask: (String) -> Unit,
    onToggleSubtask: (String, Boolean) -> Unit,
    onDeleteTask: () -> Unit,
) {
    var subInput by remember { mutableStateOf("") }
    val statusColor = TaskStatuses.firstOrNull { it.first == task.status }?.second ?: WaifuPalette.TextSecondary

    GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = MinTouchTarget)
                .clickable(onClick = onToggleExpand),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(8.dp).background(statusColor, CircleShape))
            Column(Modifier.weight(1f)) {
                Text(task.title, style = WaifuType.CardTitle.withBurmeseLineHeight(task.title))
                Text(
                    text = "${task.status} · ${task.priority}${if (subtasks.isNotEmpty()) " · ${subtasks.count { it.completed }}/${subtasks.size} subtasks" else ""}",
                    style = WaifuType.Caption,
                    color = WaifuPalette.TextSecondary,
                )
            }
            StatusChip(task.priority, tone = if (task.priority == "HIGH") ChipTone.WARNING else ChipTone.PERSONA)
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = WaifuPalette.TextSecondary,
            )
        }

        if (expanded) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                TaskStatuses.forEach { (st, dot) ->
                    ChoiceChip(
                        label = st,
                        selected = task.status == st,
                        onClick = { onChangeStatus(st) },
                        dot = dot,
                    )
                }
            }

            subtasks.forEach { sub ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Checkbox(
                        checked = sub.completed,
                        onCheckedChange = { onToggleSubtask(sub.id, it) },
                    )
                    Text(
                        text = sub.title,
                        style = WaifuType.Body.withBurmeseLineHeight(sub.title).copy(
                            textDecoration = if (sub.completed) TextDecoration.LineThrough else TextDecoration.None,
                        ),
                        color = if (sub.completed) WaifuPalette.TextSecondary else WaifuPalette.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = subInput,
                    onValueChange = { subInput = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    placeholder = { Text("Add subtask…", style = WaifuType.Caption, color = WaifuPalette.TextSecondary) },
                    textStyle = WaifuType.Caption.withBurmeseLineHeight(subInput),
                )
                IconButton(
                    modifier = Modifier.size(MinTouchTarget),
                    enabled = subInput.isNotBlank(),
                    onClick = {
                        val txt = subInput
                        subInput = ""
                        onAddSubtask(txt)
                    },
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add subtask")
                }
                IconButton(onClick = onDeleteTask, modifier = Modifier.size(MinTouchTarget)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete task", tint = WaifuPalette.DangerText)
                }
            }
        }
    }
}
