package com.phoesai.waifuagent.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.SupportAgent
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
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.liquidGlass

/** A single item inside the Side Drawer's primary list or collapsible `More` section. */
data class DrawerMenuItem(
    val id: String,
    val label: String,
    val icon: ImageVector,
    val badgeText: String? = null,
)

/** Default primary drawer items tailored for Project Waifu. */
fun defaultPrimaryDrawerItems(): List<DrawerMenuItem> = listOf(
    DrawerMenuItem("channels", "Messaging channels", Icons.Rounded.ChatBubbleOutline),
    DrawerMenuItem("browser", "Browser", Icons.Rounded.Public),
    DrawerMenuItem("saved_tasks", "Saved tasks", Icons.Rounded.StarOutline),
    DrawerMenuItem("scheduled_tasks", "Scheduled tasks", Icons.Rounded.Schedule),
)

/** Default collapsible `More` items that users can long-press to reorder. */
fun defaultMoreDrawerItems(): List<DrawerMenuItem> = listOf(
    DrawerMenuItem("files", "Files", Icons.Rounded.FolderOpen),
    DrawerMenuItem("assistant", "Assistant tools", Icons.Rounded.SupportAgent),
    DrawerMenuItem("new_project", "New project", Icons.Rounded.CreateNewFolder),
)

/**
 * Side Drawer with Collapsible `More` Reorder & Sticky Chat Search Footer (Task F1.2).
 *
 * Uses shared [WaifuThemeTokens] and [Modifier.liquidGlass].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WaifuSideDrawer(
    persona: WaifuPersona,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    primaryItems: List<DrawerMenuItem> = remember { defaultPrimaryDrawerItems() },
    moreItems: List<DrawerMenuItem> = remember { defaultMoreDrawerItems() },
    settingsHasAlert: Boolean = false,
    onNewChatClick: () -> Unit = {},
    onItemClick: (DrawerMenuItem) -> Unit = {},
    onMoreItemsReordered: (List<DrawerMenuItem>) -> Unit = {},
    onSettingsClick: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var moreExpanded by remember { mutableStateOf(true) }
    var reorderMode by remember { mutableStateOf(false) }
    var editableMoreItems by remember(moreItems) { mutableStateOf(moreItems) }
    val colors = LocalWaifuColors.current
    val accent = colors.primary

    Column(
        modifier = modifier
            .fillMaxHeight()
            .width(304.dp)
            .background(colors.background)
            .border(width = 1.dp, color = accent.copy(alpha = 0.22f))
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        // Header: App / Persona brand + New Chat button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(accent.copy(alpha = 0.18f))
                        .border(1.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = persona.displayName.take(1).uppercase(),
                        color = accent,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Text(
                    text = persona.displayName,
                    color = WaifuThemeTokens.InkPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            IconButton(
                onClick = onNewChatClick,
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, WaifuThemeTokens.GlassBorderLight, CircleShape),
            ) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = "New Chat",
                    tint = WaifuThemeTokens.InkPrimary,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Scrollable menu body
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            primaryItems.forEach { item ->
                DrawerRow(
                    item = item,
                    accent = accent,
                    onClick = { onItemClick(item) },
                )
            }

            Spacer(Modifier.height(6.dp))

            // Collapsible "More" section header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .liquidGlass(accentColor = accent, cornerRadius = 14.dp)
                    .padding(vertical = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { moreExpanded = !moreExpanded }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = WaifuThemeTokens.InkPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "More",
                            color = WaifuThemeTokens.InkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Icon(
                            imageVector = if (moreExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (moreExpanded) "Collapse More" else "Expand More",
                            tint = WaifuThemeTokens.InkSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    if (reorderMode) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(accent.copy(alpha = 0.2f))
                                .clickable {
                                    reorderMode = false
                                    onMoreItemsReordered(editableMoreItems)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Done reordering",
                                tint = accent,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = "Done",
                                color = accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    } else {
                        Text(
                            text = "Long-press to reorder",
                            color = WaifuThemeTokens.InkSecondary,
                            fontSize = 11.sp,
                        )
                    }
                }

                AnimatedVisibility(
                    visible = moreExpanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 6.dp)) {
                        editableMoreItems.forEachIndexed { index, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .combinedClickable(
                                        onClick = { if (!reorderMode) onItemClick(item) },
                                        onLongClick = { reorderMode = true },
                                    )
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = item.icon,
                                    contentDescription = null,
                                    tint = if (reorderMode) accent else WaifuThemeTokens.InkSecondary,
                                    modifier = Modifier.size(19.dp),
                                )
                                Text(
                                    text = item.label,
                                    color = WaifuThemeTokens.InkPrimary,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                if (reorderMode) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                        IconButton(
                                            onClick = {
                                                if (index > 0) {
                                                    editableMoreItems = editableMoreItems.toMutableList().apply {
                                                        val moved = removeAt(index)
                                                        add(index - 1, moved)
                                                    }
                                                }
                                            },
                                            enabled = index > 0,
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = "Move up",
                                                tint = if (index > 0) WaifuThemeTokens.InkPrimary else WaifuThemeTokens.InkSecondary.copy(alpha = 0.35f),
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (index < editableMoreItems.lastIndex) {
                                                    editableMoreItems = editableMoreItems.toMutableList().apply {
                                                        val moved = removeAt(index)
                                                        add(index + 1, moved)
                                                    }
                                                }
                                            },
                                            enabled = index < editableMoreItems.lastIndex,
                                            modifier = Modifier.size(28.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowDownward,
                                                contentDescription = "Move down",
                                                tint = if (index < editableMoreItems.lastIndex) {
                                                    WaifuThemeTokens.InkPrimary
                                                } else {
                                                    WaifuThemeTokens.InkSecondary.copy(alpha = 0.35f)
                                                },
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        HorizontalDivider(
            color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.35f),
            modifier = Modifier.padding(vertical = 10.dp),
        )

        // Sticky Drawer Footer: Search chats + Settings gear with optional alert dot
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(colors.surface)
                    .border(1.dp, WaifuThemeTokens.GlassBorderLight, RoundedCornerShape(22.dp))
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = WaifuThemeTokens.InkSecondary,
                    modifier = Modifier.size(18.dp),
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (searchQuery.isEmpty()) {
                        Text(
                            text = "Search chats",
                            color = WaifuThemeTokens.InkSecondary,
                            fontSize = 13.sp,
                        )
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = WaifuThemeTokens.InkPrimary, fontSize = 13.sp),
                        cursorBrush = SolidColor(accent),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .border(1.dp, WaifuThemeTokens.GlassBorderLight, CircleShape)
                    .clickable(onClick = onSettingsClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Settings,
                    contentDescription = "Settings",
                    tint = WaifuThemeTokens.InkPrimary,
                    modifier = Modifier.size(20.dp),
                )
                if (settingsHasAlert) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(9.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(LocalWaifuColors.current.primary),
                    )
                }
            }
        }
    }
}

@Composable
private fun DrawerRow(
    item: DrawerMenuItem,
    accent: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = item.icon,
            contentDescription = null,
            tint = WaifuThemeTokens.InkPrimary,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = item.label,
            color = WaifuThemeTokens.InkPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        item.badgeText?.let { badge ->
            Text(
                text = badge,
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
