package com.phoesai.waifuagent.ui.screens

import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.data.db.DecisionLogEntity
import com.phoesai.waifuagent.data.db.KnowledgeObjectEntity
import com.phoesai.waifuagent.data.db.MemoryRecordEntity
import com.phoesai.waifuagent.data.memory.DbResult
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.data.sync.SyncPhase
import com.phoesai.waifuagent.data.sync.SyncUiState
import com.phoesai.waifuagent.data.sync.TursoSyncRepository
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
import org.json.JSONArray

private enum class BrainSection(val label: String) {
    MEMORIES("Memories"),
    KNOWLEDGE("Knowledge"),
    DECISIONS("Decisions"),
}

private val MemoryLevelNames = listOf(
    "System & Safety Invariants",
    "Working Memory",
    "Episodic Memory",
    "Semantic Memory",
    "Preference Memory",
    "Procedural Memory",
    "Decision Memory",
    "Relationship Memory",
)

private fun parseTagsJson(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        val arr = JSONArray(raw)
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i).trim()
                if (item.isNotEmpty()) add(item)
            }
        }
    } catch (e: Exception) {
        Log.w("BrainScreen", "Malformed tags JSON (${e.javaClass.simpleName})")
        emptyList()
    }
}

@Composable
fun BrainScreen(
    repository: WaifuRepository,
    tursoSync: TursoSyncRepository,
    syncUiState: SyncUiState,
    activePersona: WaifuPersona,
    onSyncCompleted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val colors = LocalWaifuColors.current
    var section by rememberSaveable { mutableStateOf(BrainSection.MEMORIES) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var levelFilter by rememberSaveable { mutableStateOf<Int?>(null) }
    var errorBanner by remember { mutableStateOf<String?>(null) }

    var showMemoryDialog by remember { mutableStateOf(false) }
    var editingMemory by remember { mutableStateOf<MemoryRecordEntity?>(null) }
    var deletingMemory by remember { mutableStateOf<MemoryRecordEntity?>(null) }

    var showKnowledgeDialog by remember { mutableStateOf(false) }
    var editingKnowledge by remember { mutableStateOf<KnowledgeObjectEntity?>(null) }
    var deletingKnowledge by remember { mutableStateOf<KnowledgeObjectEntity?>(null) }

    var showDecisionDialog by remember { mutableStateOf(false) }

    val syncState = syncUiState
    val isSyncing = syncState.phase == SyncPhase.SYNCING || syncState.phase == SyncPhase.TESTING
    val (syncBadgeLabel, syncBadgeTone) = when {
        syncState.phase == SyncPhase.SYNCING -> "SYNCING" to ChipTone.WARNING
        syncState.phase == SyncPhase.TESTING -> "TESTING" to ChipTone.WARNING
        syncState.phase == SyncPhase.OFFLINE -> "OFFLINE" to ChipTone.NEUTRAL
        syncState.phase == SyncPhase.ERROR -> "ERROR" to ChipTone.ERROR
        syncState.phase == SyncPhase.PENDING || syncState.pendingChanges > 0 ->
            "PENDING: ${syncState.pendingChanges}" to ChipTone.WARNING
        syncState.phase == SyncPhase.OK && syncState.lastSyncAt != null ->
            "SYNCED" to ChipTone.SUCCESS
        else -> "PENDING: ${syncState.pendingChanges}" to ChipTone.NEUTRAL
    }

    val memories by remember(levelFilter, searchQuery) {
        repository.observeMemories(levelFilter, searchQuery)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val knowledgeItems by remember(searchQuery) {
        repository.observeKnowledge(searchQuery)
    }.collectAsStateWithLifecycle(initialValue = emptyList())
    val decisionItems by remember(searchQuery) {
        repository.observeDecisions(searchQuery)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // F5 Top Toolbar Row: Help, GRAPH/MATRIX segmented toggle, Fullscreen icon
        var viewMode by rememberSaveable { mutableStateOf("MATRIX") }
        var activeTaxonomy by rememberSaveable { mutableStateOf("ALL") }
        var showHelp by remember { mutableStateOf(false) }
        var showFilters by rememberSaveable { mutableStateOf(false) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = { showHelp = !showHelp },
                modifier = Modifier
                    .size(34.dp)
                    .background(colors.panelBg, CircleShape)
                    .border(1.dp, colors.panelBorder, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.HelpOutline,
                    contentDescription = "Brain help",
                    tint = colors.primary,
                    modifier = Modifier.size(18.dp),
                )
            }

            Row(
                modifier = Modifier
                    .background(colors.panelBg, RoundedCornerShape(999.dp))
                    .border(1.dp, colors.panelBorder, RoundedCornerShape(999.dp))
                    .padding(2.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                listOf("GRAPH", "MATRIX").forEach { mode ->
                    val selected = viewMode == mode
                    Text(
                        text = mode,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color(0xFF050B14) else colors.inkMuted,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) colors.primary else Color.Transparent, RoundedCornerShape(999.dp))
                            .clickable { viewMode = mode }
                            .padding(horizontal = 14.dp, vertical = 5.dp),
                    )
                }
            }

            IconButton(
                onClick = { viewMode = if (viewMode == "GRAPH") "MATRIX" else "GRAPH" },
                modifier = Modifier
                    .size(34.dp)
                    .background(colors.panelBg, RoundedCornerShape(8.dp))
                    .border(1.dp, colors.panelBorder, RoundedCornerShape(8.dp)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "Toggle graph view",
                    tint = colors.inkMuted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }

        if (showHelp) {
            GlassPanel(contentPadding = PaddingValues(10.dp)) {
                Text(
                    text = "Offline-first Room SQLite vault (L0–L7). L0 invariants are read-only and never overwritten by Turso sync.",
                    style = WaifuType.Caption,
                    color = colors.inkMuted,
                )
            }
        }

        // Taxonomy filter chips row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("ALL", "PROJECTS", "NOTES", "DOCS", "IDEAS", "DECISIONS").forEach { tag ->
                val selected = activeTaxonomy == tag
                val accent = if (tag == "PROJECTS") colors.emphasis else colors.primary
                Text(
                    text = tag,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color(0xFF050B14) else accent,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) accent else Color.Transparent, RoundedCornerShape(999.dp))
                        .border(1.dp, if (selected) accent else colors.panelBorder, RoundedCornerShape(999.dp))
                        .clickable {
                            activeTaxonomy = tag
                            if (tag == "DECISIONS") section = BrainSection.DECISIONS
                            else if (tag == "NOTES" || tag == "DOCS") section = BrainSection.KNOWLEDGE
                            else if (tag == "ALL") section = BrainSection.MEMORIES
                        }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                )
            }
        }

        // Honest summary card with Turso sync trigger
        GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Memory Vault", style = WaifuType.CardTitle)
                    Text(
                        text = "Offline-first Room SQLite · Turso libSQL sync",
                        style = WaifuType.Caption,
                        color = WaifuPalette.TextSecondary,
                    )
                }
                StatusChip(
                    text = syncBadgeLabel,
                    tone = syncBadgeTone,
                )
                IconButton(
                    modifier = Modifier.size(MinTouchTarget),
                    enabled = !isSyncing,
                    onClick = {
                        scope.launch {
                            tursoSync.syncNow(fullPull = false)
                            onSyncCompleted()
                        }
                    },
                ) {
                    Icon(
                        Icons.Rounded.Sync,
                        contentDescription = "Sync with Turso",
                        tint = if (isSyncing) WaifuPalette.Warning else colors.primary,
                    )
                }
            }
            if (!syncState.lastError.isNullOrBlank()) {
                Text(syncState.lastError.orEmpty(), style = WaifuType.Caption, color = WaifuPalette.DangerText)
            } else if (!syncState.lastSummary.isNullOrBlank()) {
                Text(
                    text = syncState.lastSummary.orEmpty(),
                    style = WaifuType.Caption,
                    color = WaifuPalette.TextSecondary,
                )
            }
        }

        errorBanner?.let { msg ->
            GlassPanel(tint = GlassTint.CRIMSON, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, style = WaifuType.Caption, color = WaifuPalette.DangerText, modifier = Modifier.weight(1f))
                    TextButton(onClick = { errorBanner = null }) { Text("Dismiss") }
                }
            }
        }

        // Filter toggle + Add button next to Search
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.weight(1f),
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = WaifuPalette.TextSecondary) },
                placeholder = { Text("Search English or မြန်မာ…", style = WaifuType.Caption, color = WaifuPalette.TextSecondary) },
                textStyle = WaifuType.Body.withBurmeseLineHeight(searchQuery),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.chipBorder,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                    focusedTextColor = WaifuPalette.TextPrimary,
                    unfocusedTextColor = WaifuPalette.TextPrimary,
                ),
            )
            IconButton(
                modifier = Modifier
                    .size(MinTouchTarget)
                    .background(if (showFilters) colors.primary.copy(alpha = 0.18f) else colors.panelBg, RoundedCornerShape(10.dp))
                    .border(1.dp, if (showFilters) colors.primary else colors.panelBorder, RoundedCornerShape(10.dp)),
                onClick = { showFilters = !showFilters },
            ) {
                Icon(
                    Icons.Rounded.FilterList,
                    contentDescription = if (showFilters) "Hide filters" else "Show filters",
                    tint = if (showFilters) colors.primary else colors.inkMuted,
                )
            }
            IconButton(
                modifier = Modifier.size(MinTouchTarget),
                onClick = {
                    when (section) {
                        BrainSection.MEMORIES -> {
                            editingMemory = null
                            showMemoryDialog = true
                        }
                        BrainSection.KNOWLEDGE -> {
                            editingKnowledge = null
                            showKnowledgeDialog = true
                        }
                        BrainSection.DECISIONS -> showDecisionDialog = true
                    }
                },
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Add entry", tint = colors.primary)
            }
        }

        // Collapsible filters (section tabs + L0-L7 chips)
        AnimatedVisibility(
            visible = showFilters,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrainSection.entries.forEach { tab ->
                        ChoiceChip(label = tab.label, selected = section == tab, onClick = { section = tab })
                    }
                }
                if (section == BrainSection.MEMORIES) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(end = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ChoiceChip(label = "ALL", selected = levelFilter == null, onClick = { levelFilter = null })
                        (0..7).forEach { lvl ->
                            ChoiceChip(label = "L$lvl", selected = levelFilter == lvl, onClick = { levelFilter = lvl })
                        }
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 16.dp),
        ) {
            when (section) {
                BrainSection.MEMORIES -> {
                    if (memories.isEmpty()) {
                        item(key = "empty-mem") {
                            GlassPanel {
                                Text("No memories match this filter yet.", style = WaifuType.Body, color = WaifuPalette.TextSecondary)
                            }
                        }
                    } else {
                        items(memories, key = { it.id }) { rec ->
                            MemoryCard(
                                record = rec,
                                onEdit = {
                                    editingMemory = rec
                                    showMemoryDialog = true
                                },
                                onDelete = { deletingMemory = rec },
                            )
                        }
                    }
                }
                BrainSection.KNOWLEDGE -> {
                    if (knowledgeItems.isEmpty()) {
                        item(key = "empty-know") {
                            GlassPanel {
                                Text("No knowledge objects yet. Tap + to create one.", style = WaifuType.Body, color = WaifuPalette.TextSecondary)
                            }
                        }
                    } else {
                        items(knowledgeItems, key = { it.id }) { item ->
                            KnowledgeCard(
                                item = item,
                                onEdit = {
                                    editingKnowledge = item
                                    showKnowledgeDialog = true
                                },
                                onDelete = { deletingKnowledge = item },
                            )
                        }
                    }
                }
                BrainSection.DECISIONS -> {
                    if (decisionItems.isEmpty()) {
                        item(key = "empty-dec") {
                            GlassPanel {
                                Text("No decision logs yet. Tap + to record a decision.", style = WaifuType.Body, color = WaifuPalette.TextSecondary)
                            }
                        }
                    } else {
                        items(decisionItems, key = { it.id }) { item ->
                            DecisionCard(item = item)
                        }
                    }
                }
            }

            // F5: 2-column L0–L7 Room Memory Count Grid
            item(key = "l0-l7-grid") {
                MemoryTierCountGrid(memories = memories)
            }

            // F5: Agent File Cabinet // Real Storage Card
            item(key = "file-cabinet") {
                AgentFileCabinetCard()
            }
        }
    }

    if (showMemoryDialog) {
        MemoryEditorDialog(
            initial = editingMemory,
            defaultPersona = activePersona.id,
            onDismiss = { showMemoryDialog = false },
            onSave = { level, title, content, tags, importance, personaId ->
                showMemoryDialog = false
                scope.launch {
                    val trimmedContent = content.trim()
                    val trimmedTitle = title.trim().ifEmpty { trimmedContent.take(48) }
                    val res = if (editingMemory == null) {
                        repository.saveMemory(level, trimmedTitle, trimmedContent, tags, importance, personaId)
                    } else {
                        repository.updateMemory(
                            editingMemory!!.copy(
                                level = level,
                                title = trimmedTitle,
                                content = trimmedContent,
                                tags = JSONArray(tags).toString(),
                                importance = importance.coerceIn(1, 10),
                                sourcePersona = personaId,
                            ),
                        )
                    }
                    if (res is DbResult.Failure) errorBanner = res.message
                }
            },
        )
    }

    deletingMemory?.let { rec ->
        val promptText = "Soft-deletes \"${rec.title}\" from local Room DB."
        AlertDialog(
            onDismissRequest = { deletingMemory = null },
            title = { Text("Delete memory?") },
            text = { Text(promptText, style = WaifuType.Body.withBurmeseLineHeight(promptText)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingMemory = null
                        scope.launch {
                            val res = repository.softDeleteMemory(rec.id)
                            if (res is DbResult.Failure) errorBanner = res.message
                        }
                    },
                ) { Text("Delete", color = WaifuPalette.DangerText) }
            },
            dismissButton = { TextButton(onClick = { deletingMemory = null }) { Text("Cancel") } },
        )
    }

    if (showKnowledgeDialog) {
        KnowledgeEditorDialog(
            initial = editingKnowledge,
            onDismiss = { showKnowledgeDialog = false },
            onSave = { title, category, content, tags ->
                showKnowledgeDialog = false
                scope.launch {
                    val res = if (editingKnowledge == null) {
                        repository.saveKnowledge(title, category, content, tags, activePersona.id)
                    } else {
                        repository.updateKnowledge(
                            editingKnowledge!!.copy(
                                title = title.trim(),
                                category = category.trim().ifEmpty { "general" },
                                content = content.trim(),
                                tags = JSONArray(tags).toString(),
                            ),
                        )
                    }
                    if (res is DbResult.Failure) errorBanner = res.message
                }
            },
        )
    }

    deletingKnowledge?.let { item ->
        val promptText = "Soft-deletes \"${item.title}\"."
        AlertDialog(
            onDismissRequest = { deletingKnowledge = null },
            title = { Text("Delete knowledge item?") },
            text = { Text(promptText, style = WaifuType.Body.withBurmeseLineHeight(promptText)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        deletingKnowledge = null
                        scope.launch {
                            val res = repository.softDeleteKnowledge(item.id)
                            if (res is DbResult.Failure) errorBanner = res.message
                        }
                    },
                ) { Text("Delete", color = WaifuPalette.DangerText) }
            },
            dismissButton = { TextButton(onClick = { deletingKnowledge = null }) { Text("Cancel") } },
        )
    }

    if (showDecisionDialog) {
        DecisionEditorDialog(
            onDismiss = { showDecisionDialog = false },
            onSave = { title, decision, rationale, alternatives, impact ->
                showDecisionDialog = false
                scope.launch {
                    val res = repository.saveDecision(title, decision, rationale, alternatives, impact)
                    if (res is DbResult.Failure) errorBanner = res.message
                }
            },
        )
    }
}

@Composable
private fun MemoryCard(
    record: MemoryRecordEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val isL0 = record.level == 0
    GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip("L${record.level}", tone = if (isL0) ChipTone.WARNING else ChipTone.PERSONA)
            Text(
                text = record.title,
                style = WaifuType.CardTitle.withBurmeseLineHeight(record.title),
                modifier = Modifier.weight(1f),
            )
            if (isL0) {
                Icon(Icons.Rounded.Lock, contentDescription = "Read-only", tint = WaifuPalette.Warning, modifier = Modifier.size(16.dp))
                StatusChip("READ-ONLY", tone = ChipTone.WARNING)
            }
        }
        Text(
            text = record.content,
            style = WaifuType.Body.withBurmeseLineHeight(record.content),
            color = WaifuPalette.TextSecondary,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "${MemoryLevelNames.getOrElse(record.level) { "Memory" }} · imp ${record.importance}/10 · ${record.sourcePersona}",
                style = WaifuType.Caption,
                color = WaifuPalette.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            if (!isL0) {
                IconButton(onClick = onEdit, modifier = Modifier.size(MinTouchTarget)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit memory", tint = WaifuPalette.TextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(MinTouchTarget)) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete memory", tint = WaifuPalette.DangerText, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun KnowledgeCard(
    item: KnowledgeObjectEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            StatusChip(item.category.uppercase(), tone = ChipTone.PERSONA)
            Text(
                text = item.title,
                style = WaifuType.CardTitle.withBurmeseLineHeight(item.title),
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            IconButton(onClick = onEdit, modifier = Modifier.size(MinTouchTarget)) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = WaifuPalette.TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(MinTouchTarget)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = WaifuPalette.DangerText, modifier = Modifier.size(18.dp))
            }
        }
        Text(
            text = item.content,
            style = WaifuType.Body.withBurmeseLineHeight(item.content),
            color = WaifuPalette.TextSecondary,
        )
    }
}

@Composable
private fun DecisionCard(item: DecisionLogEntity) {
    GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip(item.impactLevel, tone = ChipTone.WARNING)
            Text(
                text = item.title,
                style = WaifuType.CardTitle.withBurmeseLineHeight(item.title),
                modifier = Modifier.weight(1f),
            )
        }
        Text(
            text = "Decision: ${item.decision}",
            style = WaifuType.Body.withBurmeseLineHeight(item.decision),
        )
        Text(
            text = "Rationale: ${item.rationale}",
            style = WaifuType.Caption.withBurmeseLineHeight(item.rationale),
            color = WaifuPalette.TextSecondary,
        )
    }
}

@Composable
private fun MemoryEditorDialog(
    initial: MemoryRecordEntity?,
    defaultPersona: String,
    onDismiss: () -> Unit,
    onSave: (level: Int, title: String, content: String, tags: List<String>, importance: Int, personaId: String) -> Unit,
) {
    var level by remember(initial?.id) { mutableIntStateOf(initial?.level?.coerceIn(1, 7) ?: 3) }
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember(initial?.id) { mutableStateOf(initial?.content.orEmpty()) }
    var tagsText by remember(initial?.id) { mutableStateOf(parseTagsJson(initial?.tags).joinToString(", ")) }
    var importance by remember(initial?.id) { mutableIntStateOf(initial?.importance ?: 6) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Memory (L1–L7)" else "Edit Memory") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..7).forEach { lvl ->
                        ChoiceChip(label = "L$lvl", selected = level == lvl, onClick = { level = lvl })
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    textStyle = WaifuType.Body.withBurmeseLineHeight(title),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Content") },
                    textStyle = WaifuType.Body.withBurmeseLineHeight(content),
                    maxLines = 4,
                )
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags (comma-separated)") },
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Importance: $importance", style = WaifuType.Caption)
                    TextButton(onClick = { if (importance > 1) importance-- }) { Text("-") }
                    TextButton(onClick = { if (importance < 10) importance++ }) { Text("+") }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = content.isNotBlank(),
                onClick = {
                    val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(level, title, content, tags, importance, initial?.sourcePersona ?: defaultPersona)
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun KnowledgeEditorDialog(
    initial: KnowledgeObjectEntity?,
    onDismiss: () -> Unit,
    onSave: (title: String, category: String, content: String, tags: List<String>) -> Unit,
) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var category by remember(initial?.id) { mutableStateOf(initial?.category ?: "general") }
    var content by remember(initial?.id) { mutableStateOf(initial?.content.orEmpty()) }
    var tagsText by remember(initial?.id) { mutableStateOf(parseTagsJson(initial?.tags).joinToString(", ")) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Knowledge" else "Edit Knowledge") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    textStyle = WaifuType.Body.withBurmeseLineHeight(title),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = content,
                    onValueChange = { content = it },
                    label = { Text("Content") },
                    textStyle = WaifuType.Body.withBurmeseLineHeight(content),
                    maxLines = 4,
                )
                OutlinedTextField(
                    value = tagsText,
                    onValueChange = { tagsText = it },
                    label = { Text("Tags (comma-separated)") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && content.isNotBlank(),
                onClick = {
                    val tags = tagsText.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(title, category, content, tags)
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun DecisionEditorDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, decision: String, rationale: String, alternatives: List<String>, impact: String) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var decision by remember { mutableStateOf("") }
    var rationale by remember { mutableStateOf("") }
    var alternatives by remember { mutableStateOf("") }
    var impact by remember { mutableStateOf("MEDIUM") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Decision") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    textStyle = WaifuType.Body.withBurmeseLineHeight(title),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = decision,
                    onValueChange = { decision = it },
                    label = { Text("Decision") },
                    textStyle = WaifuType.Body.withBurmeseLineHeight(decision),
                    maxLines = 2,
                )
                OutlinedTextField(
                    value = rationale,
                    onValueChange = { rationale = it },
                    label = { Text("Rationale") },
                    textStyle = WaifuType.Body.withBurmeseLineHeight(rationale),
                    maxLines = 3,
                )
                OutlinedTextField(
                    value = alternatives,
                    onValueChange = { alternatives = it },
                    label = { Text("Alternatives (comma-separated)") },
                    singleLine = true,
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf("LOW", "MEDIUM", "HIGH").forEach { lvl ->
                        ChoiceChip(label = lvl, selected = impact == lvl, onClick = { impact = lvl })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = title.isNotBlank() && decision.isNotBlank(),
                onClick = {
                    val alts = alternatives.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(title, decision, rationale, alts, impact)
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun MemoryTierCountGrid(memories: List<MemoryRecordEntity>) {
    val colors = LocalWaifuColors.current
    val countsByLevel = remember(memories) {
        (0..7).associateWith { lvl -> memories.count { it.level == lvl } }
    }
    GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "L0–L7 ROOM MEMORY TIERS",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = colors.emphasis,
            )
            StatusChip(text = "${memories.size} TOTAL", tone = ChipTone.PERSONA)
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (0..7 step 2).forEach { startLevel ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    listOf(startLevel, startLevel + 1).forEach { lvl ->
                        val count = countsByLevel[lvl] ?: 0
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .background(colors.surface, RoundedCornerShape(8.dp))
                                .border(1.dp, if (lvl == 0) colors.emphasis.copy(alpha = 0.5f) else colors.panelBorder, RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "L$lvl",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (lvl == 0) colors.emphasis else colors.primary,
                                )
                                Text(
                                    text = MemoryLevelNames.getOrElse(lvl) { "Memory" },
                                    style = WaifuType.Caption,
                                    fontSize = 9.sp,
                                    color = colors.inkMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = count.toString(),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.inkPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AgentFileCabinetCard() {
    val colors = LocalWaifuColors.current
    var activeFilter by rememberSaveable { mutableStateOf("ALL") }
    var fileQuery by rememberSaveable { mutableStateOf("") }
    GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "AGENT FILE CABINET // REAL STORAGE",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                modifier = Modifier.weight(1f),
            )
            StatusChip(text = "LOCAL", tone = ChipTone.NEUTRAL)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf("ALL", "LINKS", "REPORTS / SUMMARIES", "DOWNLOADS").forEach { tab ->
                val selected = activeFilter == tab
                Text(
                    text = tab,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    color = if (selected) Color(0xFF050B14) else colors.inkMuted,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(if (selected) colors.primary else colors.surface, RoundedCornerShape(999.dp))
                        .clickable { activeFilter = tab }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        OutlinedTextField(
            value = fileQuery,
            onValueChange = { fileQuery = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Filter files...", style = WaifuType.Caption, color = colors.inkMuted) },
            textStyle = WaifuType.Caption.withBurmeseLineHeight(fileQuery),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.primary,
                unfocusedBorderColor = colors.panelBorder,
                focusedTextColor = colors.inkPrimary,
                unfocusedTextColor = colors.inkPrimary,
            ),
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(colors.surface, CircleShape)
                    .border(1.dp, colors.panelBorder, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.FolderOpen,
                    contentDescription = null,
                    tint = colors.inkMuted,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = "No files stored in this category yet.",
                style = WaifuType.Caption,
                color = colors.inkMuted,
            )
        }
    }
}
