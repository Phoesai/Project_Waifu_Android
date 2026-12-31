package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.data.db.SubtaskEntity
import com.phoesai.waifuagent.data.db.TaskEntity
import com.phoesai.waifuagent.data.memory.DbResult
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.data.reminders.ReminderScheduler
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.ui.theme.ChoiceChip
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.MinTouchTarget
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType
import com.phoesai.waifuagent.ui.theme.withBurmeseLineHeight
import kotlinx.coroutines.launch

private val TaskStatuses = listOf(
    "INBOX" to Color(0xFF06B6D4),
    "PLANNED" to Color(0xFFA78BFA),
    "IN_PROGRESS" to Color(0xFF10B981),
    "BLOCKED" to Color(0xFFF43F5E),
    "COMPLETED" to WaifuPalette.Success,
    "CANCELLED" to WaifuPalette.TextSecondary,
    "ARCHIVED" to WaifuPalette.TextSecondary,
)

private val Priorities = listOf("HIGH", "MEDIUM", "LOW")

private fun priorityColor(priority: String): Color = when (priority.uppercase()) {
    "HIGH" -> Color(0xFFF43F5E)
    "MEDIUM" -> Color(0xFFE5B842)
    else -> Color(0xFF06B6D4)
}

private fun statusLabel(status: String): String = status.replace('_', ' ')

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
    var priorityFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var newTaskTitle by rememberSaveable { mutableStateOf("") }
    var newTaskPriority by rememberSaveable { mutableStateOf("MEDIUM") }
    var newTaskPriorityMenuOpen by remember { mutableStateOf(false) }
    var newTaskDue by rememberSaveable { mutableStateOf("") }
    var expandedTaskId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletingTask by remember { mutableStateOf<TaskEntity?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    val allTasks by remember {
        repository.observeTasks(null)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val allSubtasks by repository.observeAllSubtasks()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val filteredTasks = remember(allTasks, statusFilter, priorityFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        allTasks.filter { task ->
            val matchStatus = statusFilter == null || task.status == statusFilter
            val matchPriority = priorityFilter == null || task.priority.equals(priorityFilter, ignoreCase = true)
            val matchQuery = q.isEmpty() ||
                task.title.lowercase().contains(q) ||
                (task.description?.lowercase()?.contains(q) == true) ||
                (task.projectId?.lowercase()?.contains(q) == true)
            matchStatus && matchPriority && matchQuery
        }
    }

    val statusCounts = remember(allTasks) {
        allTasks.groupingBy { it.status }.eachCount()
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        errorBanner?.let { msg ->
            GlassPanel(tint = GlassTint.CRIMSON, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, style = WaifuType.Caption, color = WaifuPalette.DangerText, modifier = Modifier.weight(1f))
                    TextButton(onClick = { errorBanner = null }) { Text("Dismiss") }
                }
            }
        }

        // F8: Top Status Filter Pills with [n] counts
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(end = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            StatusCountPill(
                label = "ALL",
                count = allTasks.size,
                selected = statusFilter == null,
                accent = colors.primary,
                onClick = { statusFilter = null },
            )
            listOf("INBOX", "PLANNED", "IN_PROGRESS", "COMPLETED").forEach { st ->
                val accent = TaskStatuses.firstOrNull { it.first == st }?.second ?: colors.primary
                StatusCountPill(
                    label = statusLabel(st),
                    count = statusCounts[st] ?: 0,
                    selected = statusFilter == st,
                    accent = accent,
                    onClick = { statusFilter = if (statusFilter == st) null else st },
                )
            }
        }

        // F8: Priority & Burmese Search Filter Card
        GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "PRIORITY:",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkMuted,
                )
                listOf<String?>(null, "HIGH", "MEDIUM", "LOW").forEach { prio ->
                    val label = prio ?: "ALL"
                    val selected = priorityFilter == prio
                    val accent = if (prio == null) colors.primary else priorityColor(prio)
                    Text(
                        text = label,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) accent else colors.inkMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) accent.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(999.dp))
                            .border(1.dp, if (selected) accent else colors.panelBorder, RoundedCornerShape(999.dp))
                            .clickable { priorityFilter = prio }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                leadingIcon = {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(18.dp))
                },
                placeholder = {
                    Text(
                        "Filter tasks by keyword or Burmese text...",
                        style = WaifuType.Caption,
                        color = colors.inkMuted,
                    )
                },
                textStyle = WaifuType.Body.withBurmeseLineHeight(searchQuery),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.panelBorder,
                    focusedTextColor = colors.inkPrimary,
                    unfocusedTextColor = colors.inkPrimary,
                ),
            )
        }

        // Quick-add task card with compact priority dropdown
        GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                Box {
                    val prioColor = priorityColor(newTaskPriority)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(prioColor.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
                            .border(1.dp, prioColor.copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .clickable { newTaskPriorityMenuOpen = true }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = newTaskPriority.take(3),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = prioColor,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Select priority",
                            tint = prioColor,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = newTaskPriorityMenuOpen,
                        onDismissRequest = { newTaskPriorityMenuOpen = false },
                    ) {
                        Priorities.forEach { prio ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = prio,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        color = priorityColor(prio),
                                    )
                                },
                                onClick = {
                                    newTaskPriority = prio
                                    newTaskPriorityMenuOpen = false
                                },
                            )
                        }
                    }
                }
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
        }

        // F8: Section Header Row (DIRECTIVE HIERARCHY [n] + FILTER echo)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckBox,
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "DIRECTIVE HIERARCHY [${filteredTasks.size}]",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.inkPrimary,
                )
            }
            Text(
                text = "FILTER: ${statusFilter?.let(::statusLabel) ?: "ALL"} • ${priorityFilter ?: "ALL"}",
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                color = colors.inkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            if (filteredTasks.isEmpty()) {
                item(key = "empty-tasks") {
                    GlassPanel {
                        Text("No tasks match the current filters.", style = WaifuType.Body, color = WaifuPalette.TextSecondary)
                    }
                }
            } else {
                items(filteredTasks, key = { it.id }) { task ->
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
private fun StatusCountPill(
    label: String,
    count: Int,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
) {
    val colors = LocalWaifuColors.current
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (selected) accent else colors.panelBg, shape)
            .border(1.dp, if (selected) accent else colors.panelBorder, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color(0xFF050B14) else colors.inkPrimary,
        )
        Text(
            text = "[$count]",
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color(0xFF050B14).copy(alpha = 0.8f) else accent,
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
    val colors = LocalWaifuColors.current
    var subInput by remember { mutableStateOf("") }
    var statusMenuOpen by remember { mutableStateOf(false) }
    val statusColor = TaskStatuses.firstOrNull { it.first == task.status }?.second ?: colors.inkMuted
    val prioColor = priorityColor(task.priority)
    val isCompleted = task.status == "COMPLETED"
    val cardShape = RoundedCornerShape(12.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.panelBg, cardShape)
            .border(1.dp, colors.panelBorder, cardShape),
    ) {
        // F8: Left accent bar tinted by priority
        Box(
            modifier = Modifier
                .width(4.dp)
                .padding(vertical = 8.dp)
                .background(prioColor),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Top Row: checkbox + title/preview + priority pill + edit + delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Checkbox(
                    checked = isCompleted,
                    onCheckedChange = { checked ->
                        onChangeStatus(if (checked) "COMPLETED" else "IN_PROGRESS")
                    },
                    modifier = Modifier.size(28.dp),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onToggleExpand),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = task.title,
                        style = WaifuType.CardTitle.withBurmeseLineHeight(task.title).copy(
                            textDecoration = if (isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                        ),
                        color = if (isCompleted) colors.inkMuted else colors.inkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!task.description.isNullOrBlank()) {
                        Text(
                            text = task.description.orEmpty(),
                            style = WaifuType.Caption.withBurmeseLineHeight(task.description.orEmpty()),
                            color = colors.inkMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (subtasks.isNotEmpty()) {
                        Text(
                            text = "${subtasks.count { it.completed }}/${subtasks.size} subtasks completed",
                            style = WaifuType.Caption,
                            color = colors.inkMuted,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .background(prioColor.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                            .border(1.dp, prioColor.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (task.priority == "HIGH") {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = prioColor,
                                modifier = Modifier.size(11.dp),
                            )
                        }
                        Text(
                            text = task.priority,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = prioColor,
                        )
                    }
                    IconButton(onClick = onToggleExpand, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.Edit,
                            contentDescription = if (expanded) "Collapse" else "Edit subtasks",
                            tint = colors.inkMuted,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                    IconButton(onClick = onDeleteTask, modifier = Modifier.size(28.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete task",
                            tint = WaifuPalette.DangerText,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                }
            }

            // Lower metadata row: STATUS dropdown pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = "STATUS:",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = colors.inkMuted,
                )
                Box {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(statusColor.copy(alpha = 0.14f), RoundedCornerShape(999.dp))
                            .border(1.dp, statusColor.copy(alpha = 0.65f), RoundedCornerShape(999.dp))
                            .clickable { statusMenuOpen = true }
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = statusLabel(task.status),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ExpandMore,
                            contentDescription = "Change status",
                            tint = statusColor,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = statusMenuOpen,
                        onDismissRequest = { statusMenuOpen = false },
                    ) {
                        TaskStatuses.forEach { (st, _) ->
                            DropdownMenuItem(
                                text = { Text(statusLabel(st), style = WaifuType.Caption) },
                                onClick = {
                                    statusMenuOpen = false
                                    onChangeStatus(st)
                                },
                            )
                        }
                    }
                }
            }

            // Footer row: project pill + target date
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                val projectLabel = task.projectId?.takeIf { it.isNotBlank() } ?: "General"
                Text(
                    text = "// $projectLabel",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    color = colors.primary,
                    modifier = Modifier
                        .border(1.dp, colors.primary.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
                if (!task.dueDate.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Schedule,
                            contentDescription = null,
                            tint = colors.inkMuted,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = "TARGET: ${task.dueDate}",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 9.sp,
                            color = colors.inkMuted,
                        )
                    }
                }
            }

            if (expanded) {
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
                }
            }
        }
    }
}
