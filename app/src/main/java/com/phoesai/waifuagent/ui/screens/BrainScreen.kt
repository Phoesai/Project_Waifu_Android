package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.phoesai.waifuagent.data.db.DecisionLogEntity
import com.phoesai.waifuagent.data.db.KnowledgeObjectEntity
import com.phoesai.waifuagent.data.db.MemoryRecordEntity
import com.phoesai.waifuagent.data.memory.DbResult
import com.phoesai.waifuagent.data.memory.WaifuRepository
import com.phoesai.waifuagent.ui.theme.ChipTone
import com.phoesai.waifuagent.ui.theme.ChoiceChip
import com.phoesai.waifuagent.ui.theme.GlassPanel
import com.phoesai.waifuagent.ui.theme.GlassTint
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.StatusChip
import com.phoesai.waifuagent.ui.theme.WaifuPalette
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuType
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

@Composable
fun BrainScreen(
    repository: WaifuRepository,
    activePersona: WaifuPersona,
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

    val pendingSyncCount by repository.observePendingSyncCount()
        .collectAsStateWithLifecycle(initialValue = 0)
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
        // Honest summary card
        GlassPanel(contentPadding = PaddingValues(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Memory Vault", style = WaifuType.CardTitle)
                    Text(
                        text = "Offline-first Room SQLite · Turso sync in P1-4b",
                        style = WaifuType.Caption,
                        color = WaifuPalette.TextSecondary,
                    )
                }
                StatusChip("PENDING: $pendingSyncCount", tone = ChipTone.WARNING)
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

        // Search + Add button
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
                textStyle = WaifuType.Body,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.chipBorder,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.14f),
                    focusedTextColor = WaifuPalette.TextPrimary,
                    unfocusedTextColor = WaifuPalette.TextPrimary,
                ),
            )
            IconButton(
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

        // Section tabs
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrainSection.entries.forEach { tab ->
                ChoiceChip(label = tab.label, selected = section == tab, onClick = { section = tab })
            }
        }

        // Level filter chips for Memories
        if (section == BrainSection.MEMORIES) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ChoiceChip(label = "ALL", selected = levelFilter == null, onClick = { levelFilter = null })
                (0..7).forEach { lvl ->
                    ChoiceChip(label = "L$lvl", selected = levelFilter == lvl, onClick = { levelFilter = lvl })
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
                    val res = if (editingMemory == null) {
                        repository.saveMemory(level, title, content, tags, importance, personaId)
                    } else {
                        repository.updateMemory(
                            editingMemory!!.copy(
                                level = level,
                                title = title,
                                content = content,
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
        AlertDialog(
            onDismissRequest = { deletingMemory = null },
            title = { Text("Delete memory?") },
            text = { Text("Soft-deletes \"${rec.title}\" from local Room DB.") },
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
                                title = title,
                                category = category,
                                content = content,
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
        AlertDialog(
            onDismissRequest = { deletingKnowledge = null },
            title = { Text("Delete knowledge item?") },
            text = { Text("Soft-deletes \"${item.title}\".") },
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
            Text(record.title, style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
            if (isL0) {
                Icon(Icons.Rounded.Lock, contentDescription = "Read-only", tint = WaifuPalette.Warning, modifier = Modifier.size(16.dp))
                StatusChip("READ-ONLY", tone = ChipTone.WARNING)
            }
        }
        Text(record.content, style = WaifuType.Body, color = WaifuPalette.TextSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "${MemoryLevelNames.getOrElse(record.level) { "Memory" }} · imp ${record.importance}/10 · ${record.sourcePersona}",
                style = WaifuType.Caption,
                color = WaifuPalette.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            if (!isL0) {
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit memory", tint = WaifuPalette.TextSecondary, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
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
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip(item.category.uppercase(), tone = ChipTone.PERSONA)
            Text(item.title, style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
            IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.Edit, contentDescription = "Edit", tint = WaifuPalette.TextSecondary, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = WaifuPalette.DangerText, modifier = Modifier.size(18.dp))
            }
        }
        Text(item.content, style = WaifuType.Body, color = WaifuPalette.TextSecondary)
    }
}

@Composable
private fun DecisionCard(item: DecisionLogEntity) {
    GlassPanel(contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatusChip(item.impactLevel, tone = ChipTone.WARNING)
            Text(item.title, style = WaifuType.CardTitle, modifier = Modifier.weight(1f))
        }
        Text("Decision: ${item.decision}", style = WaifuType.Body)
        Text("Rationale: ${item.rationale}", style = WaifuType.Caption, color = WaifuPalette.TextSecondary)
    }
}

@Composable
private fun MemoryEditorDialog(
    initial: MemoryRecordEntity?,
    defaultPersona: String,
    onDismiss: () -> Unit,
    onSave: (level: Int, title: String, content: String, tags: List<String>, importance: Int, personaId: String) -> Unit,
) {
    var level by remember { mutableIntStateOf(initial?.level?.coerceIn(1, 7) ?: 3) }
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var content by remember { mutableStateOf(initial?.content.orEmpty()) }
    var tagsText by remember { mutableStateOf("") }
    var importance by remember { mutableIntStateOf(initial?.importance ?: 6) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Memory (L1–L7)" else "Edit Memory") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    (1..7).forEach { lvl ->
                        ChoiceChip(label = "L$lvl", selected = level == lvl, onClick = { level = lvl })
                    }
                }
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Content") }, maxLines = 4)
                OutlinedTextField(value = tagsText, onValueChange = { tagsText = it }, label = { Text("Tags (comma-separated)") }, singleLine = true)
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
    var title by remember { mutableStateOf(initial?.title.orEmpty()) }
    var category by remember { mutableStateOf(initial?.category ?: "general") }
    var content by remember { mutableStateOf(initial?.content.orEmpty()) }
    var tagsText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New Knowledge" else "Edit Knowledge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(value = category, onValueChange = { category = it }, label = { Text("Category") }, singleLine = true)
                OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Content") }, maxLines = 4)
                OutlinedTextField(value = tagsText, onValueChange = { tagsText = it }, label = { Text("Tags (comma-separated)") }, singleLine = true)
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, singleLine = true)
                OutlinedTextField(value = decision, onValueChange = { decision = it }, label = { Text("Decision") }, maxLines = 2)
                OutlinedTextField(value = rationale, onValueChange = { rationale = it }, label = { Text("Rationale") }, maxLines = 3)
                OutlinedTextField(value = alternatives, onValueChange = { alternatives = it }, label = { Text("Alternatives (comma-separated)") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
