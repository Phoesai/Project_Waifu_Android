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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuPersona

private val FilesOledBg = Color(0xFF05070D)
private val FilesSurface = Color(0xFF0B1120)
private val FilesSurfaceGlass = Color(0xCC0B1120)
private val FilesBorderLight = Color(0x33FFFFFF)
private val FilesInkPrimary = Color(0xFFF1F5F9)
private val FilesInkSecondary = Color(0xFF94A3B8)
private val FilesInkMuted = Color(0xFF64748B)

enum class FileTypeFilter(val label: String) {
    ALL("All file types"),
    IMAGES("Images"),
    PDFS("PDFs"),
    AUDIO("Audio"),
    VIDEO("Video"),
    OTHER("Other files"),
}

data class ManagedFileItem(
    val id: String,
    val name: String,
    val type: FileTypeFilter,
    val conversationTitle: String,
    val sourceLabel: String,
    val sizeLabel: String,
)

/**
 * Multi-Filter Files Manager (Frontend Backlog — Task F1.6).
 *
 * Self-contained with zero dependencies on unmerged theme PRs so CI builds cleanly on `main`:
 * - Top bar with `Back`, `Files`, and `Select` / `Done` multi-select toggle.
 * - `Search file names` bar.
 * - 3 inline filter dropdowns: `All conversations`, `All sources`, `All file types`.
 * - Honest empty state (`No files yet`).
 */
@Composable
fun FilesManagerScreen(
    persona: WaifuPersona,
    files: List<ManagedFileItem> = emptyList(),
    onBack: () -> Unit = {},
    onFileClick: (ManagedFileItem) -> Unit = {},
    onSelectionConfirmed: (Set<String>) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = persona.primaryAccent
    var searchQuery by remember { mutableStateOf("") }
    var selectMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(emptySet<String>()) }

    var selectedConversation by remember { mutableStateOf("All conversations") }
    var selectedSource by remember { mutableStateOf("All sources") }
    var selectedFileType by remember { mutableStateOf(FileTypeFilter.ALL) }

    val conversationOptions = remember(files) {
        listOf("All conversations") + files.map { it.conversationTitle }.distinct().sorted()
    }
    val sourceOptions = remember(files) {
        listOf("All sources") + files.map { it.sourceLabel }.distinct().sorted()
    }

    val filteredFiles = remember(files, searchQuery, selectedConversation, selectedSource, selectedFileType) {
        val query = searchQuery.trim().lowercase()
        files.filter { item ->
            val matchesQuery = query.isEmpty() || item.name.lowercase().contains(query)
            val matchesConversation = selectedConversation == "All conversations" || item.conversationTitle == selectedConversation
            val matchesSource = selectedSource == "All sources" || item.sourceLabel == selectedSource
            val matchesType = selectedFileType == FileTypeFilter.ALL || item.type == selectedFileType
            matchesQuery && matchesConversation && matchesSource && matchesType
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(FilesOledBg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Top bar: Back, Files, Select / Done
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = FilesInkPrimary,
                )
            }
            Text(
                text = if (selectMode && selectedIds.isNotEmpty()) "${selectedIds.size} selected" else "Files",
                color = FilesInkPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (selectMode) "Done" else "Select",
                color = if (selectMode) accent else FilesInkSecondary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        if (selectMode && selectedIds.isNotEmpty()) {
                            onSelectionConfirmed(selectedIds)
                        }
                        selectMode = !selectMode
                        if (!selectMode) selectedIds = emptySet()
                    }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }

        // Search file names bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(FilesSurfaceGlass)
                .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(23.dp))
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                tint = FilesInkSecondary,
                modifier = Modifier.size(18.dp),
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (searchQuery.isEmpty()) {
                    Text(
                        text = "Search file names",
                        color = FilesInkMuted,
                        fontSize = 14.sp,
                    )
                }
                BasicTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    singleLine = true,
                    textStyle = TextStyle(color = FilesInkPrimary, fontSize = 14.sp),
                    cursorBrush = SolidColor(accent),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        // 3 Inline filter dropdowns
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InlineFilterDropdown(
                label = selectedConversation,
                options = conversationOptions,
                selectedOption = selectedConversation,
                accent = accent,
                onOptionSelected = { selectedConversation = it },
            )
            InlineFilterDropdown(
                label = selectedSource,
                options = sourceOptions,
                selectedOption = selectedSource,
                accent = accent,
                onOptionSelected = { selectedSource = it },
            )
            InlineFilterDropdown(
                label = selectedFileType.label,
                options = FileTypeFilter.entries.map { it.label },
                selectedOption = selectedFileType.label,
                accent = accent,
                onOptionSelected = { label ->
                    selectedFileType = FileTypeFilter.entries.firstOrNull { it.label == label } ?: FileTypeFilter.ALL
                },
            )
        }

        HorizontalDivider(color = FilesBorderLight.copy(alpha = 0.25f))

        // File list or honest empty state
        if (filteredFiles.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (files.isEmpty()) "No files yet" else "No files match your filters",
                    color = FilesInkSecondary,
                    fontSize = 14.sp,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filteredFiles, key = { it.id }) { item ->
                    val isSelected = item.id in selectedIds
                    FileItemRow(
                        item = item,
                        accent = accent,
                        selectMode = selectMode,
                        selected = isSelected,
                        onClick = {
                            if (selectMode) {
                                selectedIds = if (isSelected) selectedIds - item.id else selectedIds + item.id
                            } else {
                                onFileClick(item)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun InlineFilterDropdown(
    label: String,
    options: List<String>,
    selectedOption: String,
    accent: Color,
    onOptionSelected: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Box {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(10.dp))
                .background(if (expanded) accent.copy(alpha = 0.16f) else FilesSurfaceGlass)
                .border(
                    1.dp,
                    if (expanded) accent else FilesBorderLight.copy(alpha = 0.45f),
                    RoundedCornerShape(10.dp),
                )
                .clickable { expanded = true }
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                color = if (expanded) accent else FilesInkPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = if (expanded) accent else FilesInkSecondary,
                modifier = Modifier.size(16.dp),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(FilesSurface),
        ) {
            options.forEach { option ->
                val isSelected = option == selectedOption
                DropdownMenuItem(
                    text = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = option,
                                color = if (isSelected) accent else FilesInkPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                            if (isSelected) {
                                Spacer(Modifier.size(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    },
                    onClick = {
                        expanded = false
                        onOptionSelected(option)
                    },
                )
            }
        }
    }
}

@Composable
private fun FileItemRow(
    item: ManagedFileItem,
    accent: Color,
    selectMode: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else FilesSurfaceGlass)
            .border(
                1.dp,
                if (selected) accent else FilesBorderLight.copy(alpha = 0.4f),
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = fileTypeIcon(item.type),
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(accent.copy(alpha = 0.12f))
                .padding(8.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = FilesInkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${item.conversationTitle} · ${item.sourceLabel} · ${item.sizeLabel}",
                color = FilesInkSecondary,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (selectMode) {
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent else Color.Transparent)
                    .border(
                        1.5.dp,
                        if (selected) accent else FilesInkSecondary,
                        CircleShape,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = Color.Black,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

private fun fileTypeIcon(type: FileTypeFilter): ImageVector = when (type) {
    FileTypeFilter.IMAGES -> Icons.Rounded.Image
    FileTypeFilter.PDFS -> Icons.Rounded.PictureAsPdf
    FileTypeFilter.AUDIO -> Icons.Rounded.AudioFile
    FileTypeFilter.VIDEO -> Icons.Rounded.VideoFile
    FileTypeFilter.OTHER -> Icons.Rounded.InsertDriveFile
    FileTypeFilter.ALL -> Icons.Rounded.Description
}
