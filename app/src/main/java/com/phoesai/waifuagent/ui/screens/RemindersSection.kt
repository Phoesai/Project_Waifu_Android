package com.phoesai.waifuagent.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.data.db.ReminderEntity
import com.phoesai.waifuagent.data.memory.DbResult
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.data.reminders.ClockIntentResult
import com.phoesai.waifuagent.data.reminders.ClockIntents
import com.phoesai.waifuagent.data.reminders.ReminderScheduler
import com.phoesai.waifuagent.data.reminders.ReminderTimes
import com.phoesai.waifuagent.data.reminders.ScheduleResult
import com.phoesai.waifuagent.data.reminders.describe
import com.phoesai.waifuagent.data.settings.AppSettings
import com.phoesai.waifuagent.ui.canAskAgain
import com.phoesai.waifuagent.ui.notificationSettingsIntent
import com.phoesai.waifuagent.ui.openScreen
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
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class ReminderPreset(val label: String, private val minutes: Long?) {
    MIN_5("+5m", 5),
    MIN_15("+15m", 15),
    MIN_30("+30m", 30),
    HOUR_1("+1h", 60),
    TOMORROW("Tomorrow 09:00", null);

    fun resolve(now: Instant, zone: ZoneId): Instant =
        if (minutes != null) now.plusSeconds(minutes * 60) else ReminderTimes.tomorrowMorning(now, zone)
}

private class SectionNotice(val text: String, val isError: Boolean)

@Composable
fun RemindersSection(
    repository: WaifuRepository,
    scheduler: ReminderScheduler,
    settings: AppSettings,
    persona: WaifuPersona,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val zone = remember(settings.timezone) { ReminderTimes.zoneOf(settings.timezone) }
    val now by produceState(initialValue = Instant.now()) {
        while (true) {
            delay(15_000L)
            value = Instant.now()
        }
    }
    var notice by remember { mutableStateOf<SectionNotice?>(null) }
    var deleting by remember { mutableStateOf<ReminderEntity?>(null) }
    val reminders by remember(repository) { repository.observeReminders() }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    // Upcoming first, then missed ones, then completed ones.
    val sorted = remember(reminders, now) {
        reminders.sortedBy { if (it.completed) 2 else if (it.isPast(now)) 1 else 0 }
    }

    fun reportSchedule(result: ScheduleResult, prefix: String) {
        val alarmSet = result is ScheduleResult.Exact || result is ScheduleResult.InexactFallback
        notice = SectionNotice("$prefix ${result.describe()}", isError = !alarmSet)
    }

    fun setCompleted(reminder: ReminderEntity, completed: Boolean) {
        scope.launch {
            when (val res = repository.setReminderCompleted(reminder.id, completed)) {
                is DbResult.Failure -> notice = SectionNotice(res.message, isError = true)
                is DbResult.Success -> when {
                    completed -> scheduler.cancel(reminder.id)
                    !res.value.isPast(Instant.now()) -> reportSchedule(scheduler.schedule(res.value), "Active again.")
                }
            }
        }
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        notice?.let { current ->
            GlassPanel(
                tint = if (current.isError) GlassTint.CRIMSON else GlassTint.CYAN,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = current.text,
                        style = WaifuType.Caption.withBurmeseLineHeight(current.text),
                        color = if (current.isError) WaifuPalette.DangerText else WaifuPalette.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { notice = null }) { Text("Dismiss") }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            item(key = "delivery-status") {
                DeliveryStatusCard(scheduler, onError = { notice = SectionNotice(it, isError = true) })
            }
            item(key = "add-reminder") {
                AddReminderCard(zone, settings.timezone) { title, dueAt, onSaved ->
                    scope.launch {
                        when (val res = repository.createReminder(title, null, ReminderTimes.toUtcIso(dueAt), persona.id)) {
                            is DbResult.Failure -> notice = SectionNotice(res.message, isError = true)
                            is DbResult.Success -> {
                                onSaved()
                                reportSchedule(
                                    scheduler.schedule(res.value),
                                    prefix = "Saved for ${ReminderTimes.format(dueAt, zone)}.",
                                )
                            }
                        }
                    }
                }
            }
            item(key = "quick-clock") {
                QuickClockCard { result ->
                    notice = when (result) {
                        ClockIntentResult.Opened ->
                            SectionNotice("Opened the Clock app. Check there that it was saved or started.", isError = false)
                        is ClockIntentResult.Failed -> SectionNotice(result.message, isError = true)
                    }
                }
            }
            if (sorted.isEmpty()) {
                item(key = "empty-reminders") {
                    GlassPanel {
                        Text("No reminders yet.", style = WaifuType.Body, color = WaifuPalette.TextSecondary)
                    }
                }
            } else {
                items(sorted, key = { it.id }) { reminder ->
                    ReminderCard(
                        reminder = reminder,
                        isPast = reminder.isPast(now),
                        zone = zone,
                        onCompletedChange = { setCompleted(reminder, it) },
                        onDelete = { deleting = reminder },
                    )
                }
            }
        }
    }

    deleting?.let { reminder ->
        val prompt = "\"${reminder.title}\" will be deleted and its alarm cancelled."
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete reminder?") },
            text = { Text(prompt, style = WaifuType.Body.withBurmeseLineHeight(prompt)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        scope.launch {
                            when (val res = repository.softDeleteReminder(reminder.id)) {
                                is DbResult.Failure -> notice = SectionNotice(res.message, isError = true)
                                is DbResult.Success -> scheduler.cancel(reminder.id)
                            }
                        }
                    },
                ) { Text("Delete", color = WaifuPalette.DangerText) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

private fun ReminderEntity.isPast(now: Instant): Boolean =
    ReminderTimes.parseIso(reminderTime)?.let { !it.isAfter(now) } ?: false

/** Real notification and exact alarm permission state, read again whenever the screen resumes. */
@Composable
private fun DeliveryStatusCard(scheduler: ReminderScheduler, onError: (String) -> Unit) {
    val context = LocalContext.current
    var canNotify by remember { mutableStateOf(ReminderScheduler.canNotify(context)) }
    var exact by remember { mutableStateOf(scheduler.canScheduleExact()) }
    var askAgain by rememberSaveable { mutableStateOf(Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) }
    LifecycleResumeEffect(scheduler) {
        canNotify = ReminderScheduler.canNotify(context)
        exact = scheduler.canScheduleExact()
        onPauseOrDispose { }
    }
    val notificationPermission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            canNotify = ReminderScheduler.canNotify(context)
            // Granted but still blocked, or denied for good: only the settings screen can help now.
            askAgain = !granted && context.canAskAgain(Manifest.permission.POST_NOTIFICATIONS)
        }

    GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        StatusRow("Notifications", if (canNotify) "ALLOWED" else "OFF", isGood = canNotify) {
            if (!canNotify) {
                TextButton(
                    onClick = {
                        if (askAgain && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            context.openScreen(context.notificationSettingsIntent())?.let(onError)
                        }
                    },
                ) { Text(if (askAgain) "Allow" else "Open settings") }
            }
        }
        StatusRow("Exact alarm", if (exact) "EXACT" else "INEXACT", isGood = exact) {
            val settingsIntent = if (exact) null else scheduler.buildExactAlarmSettingsIntent()
            if (settingsIntent != null) {
                TextButton(onClick = { context.openScreen(settingsIntent)?.let(onError) }) { Text("Open settings") }
            }
        }
        if (!canNotify || !exact) {
            Text(
                text = listOfNotNull(
                    "Reminders cannot appear while notifications are off.".takeIf { !canNotify },
                    "Without exact alarms, Android may deliver reminders late.".takeIf { !exact },
                ).joinToString(" "),
                style = WaifuType.Caption,
                color = WaifuPalette.Warning,
            )
        }
    }
}

@Composable
private fun StatusRow(title: String, status: String, isGood: Boolean, action: @Composable () -> Unit) {
    Row(
        modifier = Modifier.heightIn(min = 32.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, style = WaifuType.Body, modifier = Modifier.weight(1f))
        action()
        StatusChip(status, tone = if (isGood) ChipTone.SUCCESS else ChipTone.WARNING)
    }
}

@Composable
private fun AddReminderCard(
    zone: ZoneId,
    timezone: String,
    onAdd: (title: String, dueAt: Instant, onSaved: () -> Unit) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    var preset by rememberSaveable { mutableStateOf<ReminderPreset?>(ReminderPreset.MIN_15) }
    var time by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }

    fun add() {
        val now = Instant.now()
        val input = preset?.let { ReminderTimes.Input.Valid(it.resolve(now, zone)) }
            ?: ReminderTimes.resolveInput(date, time, now, zone)
        when (input) {
            is ReminderTimes.Input.Invalid -> problem = input.message
            is ReminderTimes.Input.Valid -> {
                problem = null
                onAdd(title.trim(), input.instant) {
                    title = ""
                    time = ""
                    date = ""
                    preset = ReminderPreset.MIN_15
                }
            }
        }
    }

    GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassTextField(title, { title = it }, "Remind me to… (EN or မြန်မာ)")
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ReminderPreset.entries.forEach { option ->
                ChoiceChip(
                    label = option.label,
                    selected = preset == option,
                    onClick = {
                        preset = option
                        time = ""
                        date = ""
                        problem = null
                    },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(
                value = time,
                onValueChange = {
                    time = it
                    preset = null
                },
                placeholder = "HH:mm",
                modifier = Modifier.weight(1f),
            )
            GlassTextField(
                value = date,
                onValueChange = {
                    date = it
                    preset = null
                },
                placeholder = "YYYY-MM-DD",
                modifier = Modifier.weight(1f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = problem ?: "Typed times use $timezone. A time without a date means the next time it comes round.",
                style = WaifuType.Caption,
                color = if (problem != null) WaifuPalette.DangerText else WaifuPalette.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            Button(
                onClick = ::add,
                enabled = title.isNotBlank(),
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) { Text("Add") }
        }
    }
}

@Composable
private fun QuickClockCard(onResult: (ClockIntentResult) -> Unit) {
    val context = LocalContext.current
    var alarmTime by rememberSaveable { mutableStateOf("") }

    GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Quick Alarm & Timer", style = WaifuType.CardTitle)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(5, 10, 25).forEach { minutes ->
                ChoiceChip(
                    label = "+${minutes}m",
                    selected = false,
                    onClick = { onResult(ClockIntents.openSetTimer(context, minutes * 60, message = null)) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassTextField(alarmTime, { alarmTime = it }, "Alarm HH:mm", Modifier.weight(1f))
            OutlinedButton(
                onClick = {
                    val time = ReminderTimes.parseClock(alarmTime)
                    onResult(
                        if (time == null) {
                            ClockIntentResult.Failed("Use 24-hour time like 06:30.")
                        } else {
                            ClockIntents.openSetAlarm(context, time.hour, time.minute, message = null)
                        },
                    )
                },
                enabled = alarmTime.isNotBlank(),
                modifier = Modifier.heightIn(min = MinTouchTarget),
            ) { Text("Open Clock") }
        }
    }
}

@Composable
private fun GlassTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        singleLine = true,
        placeholder = {
            Text(
                text = placeholder,
                style = WaifuType.Caption.withBurmeseLineHeight(placeholder),
                color = WaifuPalette.TextSecondary,
                maxLines = 1,
            )
        },
        textStyle = WaifuType.Body.withBurmeseLineHeight(value),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = LocalWaifuColors.current.chipBorder,
            unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
            focusedTextColor = WaifuPalette.TextPrimary,
            unfocusedTextColor = WaifuPalette.TextPrimary,
        ),
    )
}

@Composable
private fun ReminderCard(
    reminder: ReminderEntity,
    isPast: Boolean,
    zone: ZoneId,
    onCompletedChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    val dueAt = remember(reminder.reminderTime, zone) {
        ReminderTimes.parseIso(reminder.reminderTime)?.let { ReminderTimes.format(it, zone) } ?: "Invalid time"
    }
    GlassPanel(contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Checkbox(
                checked = reminder.completed,
                onCheckedChange = onCompletedChange,
                modifier = Modifier.size(MinTouchTarget),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    text = reminder.title,
                    style = WaifuType.Body.withBurmeseLineHeight(reminder.title).copy(
                        textDecoration = if (reminder.completed) TextDecoration.LineThrough else TextDecoration.None,
                    ),
                    color = if (reminder.completed) WaifuPalette.TextSecondary else WaifuPalette.TextPrimary,
                )
                reminder.description?.takeIf { it.isNotBlank() }?.let { description ->
                    Text(
                        text = description,
                        style = WaifuType.Caption.withBurmeseLineHeight(description),
                        color = WaifuPalette.TextSecondary,
                    )
                }
                Text(dueAt, style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
            }
            when {
                reminder.completed -> StatusChip("DONE", tone = ChipTone.SUCCESS)
                isPast -> StatusChip("PAST DUE", tone = ChipTone.WARNING)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(MinTouchTarget)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete reminder", tint = WaifuPalette.DangerText)
            }
        }
    }
}
