package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.LocalWaifuColors
import com.phoesai.waifuagent.ui.theme.WaifuGridBackdrop
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.liquidGlass
import kotlin.math.roundToInt

enum class BrainViewMode(val label: String) {
    GRAPH("GRAPH"),
    MATRIX("MATRIX"),
}

enum class BrainNodeCategory(val label: String) {
    ALL("ALL"),
    PROJECTS("PROJECTS"),
    NOTES("NOTES"),
    DOCS("DOCS"),
    IDEAS("IDEAS"),
    DECISIONS("DECISIONS"),
}

data class BrainGraphNode(
    val id: String,
    val title: String,
    val category: BrainNodeCategory,
    val summary: String = "",
    /** Normalized position in [0f..1f] space for the interactive graph canvas. */
    val xFraction: Float = 0.5f,
    val yFraction: Float = 0.5f,
    val linkedIds: List<String> = emptyList(),
)

/**
 * Interactive BRAIN Knowledge Graph & Node Search UI (Task F3.2).
 *
 * Matches the dark OLED cyber-grid aesthetic (persona-tinted dual-scale grid + subtle accent rings)
 * with honest empty/filtered states — never invents fake memory nodes or metrics.
 */
@Composable
fun BrainGraphScreen(
    nodes: List<BrainGraphNode>,
    persona: WaifuPersona,
    onBack: (() -> Unit)? = null,
    onAddNote: () -> Unit = {},
    onAddDecision: () -> Unit = {},
    onNodeClick: (BrainGraphNode) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var viewMode by remember { mutableStateOf(BrainViewMode.GRAPH) }
    var selectedCategory by remember { mutableStateOf(BrainNodeCategory.ALL) }
    var searchQuery by remember { mutableStateOf("") }
    var zoom by remember { mutableFloatStateOf(1f) }
    var selectedNodeId by remember { mutableStateOf<String?>(null) }
    val colors = LocalWaifuColors.current

    val filteredNodes = remember(nodes, selectedCategory, searchQuery) {
        val query = searchQuery.trim().lowercase()
        nodes.filter { node ->
            val matchesCategory = selectedCategory == BrainNodeCategory.ALL || node.category == selectedCategory
            val matchesQuery = query.isEmpty() ||
                node.title.lowercase().contains(query) ||
                node.summary.lowercase().contains(query)
            matchesCategory && matchesQuery
        }
    }

    WaifuGridBackdrop(
        modifier = modifier,
        primaryGlow = persona.primaryAccent,
        secondaryGlow = persona.secondaryAccent,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Top mode switcher: optional Back button + GRAPH vs MATRIX
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(LocalWaifuColors.current.panelBg)
                            .border(1.dp, WaifuThemeTokens.GlassBorderLight, RoundedCornerShape(10.dp)),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = WaifuThemeTokens.InkPrimary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                BrainViewMode.entries.forEach { mode ->
                    val active = viewMode == mode
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (active) persona.primaryAccent.copy(alpha = 0.22f)
                                else LocalWaifuColors.current.panelBg,
                            )
                            .border(
                                1.dp,
                                if (active) persona.primaryAccent else WaifuThemeTokens.GlassBorderLight,
                                RoundedCornerShape(10.dp),
                            )
                            .clickable { viewMode = mode }
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (mode == BrainViewMode.GRAPH) Icons.Rounded.Hub else Icons.Rounded.GridView,
                            contentDescription = null,
                            tint = if (active) persona.primaryAccent else WaifuThemeTokens.InkSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = mode.label,
                            color = if (active) WaifuThemeTokens.InkPrimary else WaifuThemeTokens.InkSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.8.sp,
                        )
                    }
                }
            }

            // Category filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(end = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BrainNodeCategory.entries.forEach { category ->
                    val active = selectedCategory == category
                    val accent = when (category) {
                        BrainNodeCategory.DECISIONS -> WaifuThemeTokens.ZeroTwoPrimary
                        BrainNodeCategory.PROJECTS -> WaifuThemeTokens.AliceEmphasis
                        else -> persona.primaryAccent
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) accent.copy(alpha = 0.24f) else LocalWaifuColors.current.panelBg)
                            .border(
                                1.dp,
                                if (active) accent else WaifuThemeTokens.GlassBorderLight,
                                RoundedCornerShape(8.dp),
                            )
                            .clickable { selectedCategory = category }
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = category.label,
                            color = if (active) WaifuThemeTokens.InkPrimary else WaifuThemeTokens.InkSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.6.sp,
                        )
                    }
                }
            }

            // Node search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                placeholder = {
                    Text(
                        text = "Search nodes & projects...",
                        color = WaifuThemeTokens.InkMuted,
                        fontSize = 13.sp,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = WaifuThemeTokens.InkSecondary,
                    )
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.primary,
                    unfocusedBorderColor = colors.chipBorder.copy(alpha = 0.45f),
                    focusedTextColor = WaifuThemeTokens.InkPrimary,
                    unfocusedTextColor = WaifuThemeTokens.InkPrimary,
                    focusedContainerColor = LocalWaifuColors.current.panelBg,
                    unfocusedContainerColor = LocalWaifuColors.current.panelBg,
                ),
                shape = RoundedCornerShape(10.dp),
            )

            // Main content: Graph Canvas or Matrix List
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .liquidGlass(accentColor = persona.primaryAccent, cornerRadius = 14.dp),
            ) {
                if (filteredNodes.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (nodes.isEmpty()) {
                                "No memory nodes yet. Tap + NOTE or + DECISION to add one."
                            } else {
                                "No nodes match your current filter."
                            },
                            color = WaifuThemeTokens.InkSecondary,
                            fontSize = 13.sp,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                } else if (viewMode == BrainViewMode.GRAPH) {
                    GraphCanvasView(
                        nodes = filteredNodes,
                        zoom = zoom,
                        selectedNodeId = selectedNodeId,
                        accentColor = colors.primary,
                        secondaryRingColor = colors.secondary,
                        onNodeSelect = { node ->
                            selectedNodeId = node.id
                            onNodeClick(node)
                        },
                    )
                    // Floating zoom controls
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(LocalWaifuColors.current.panelBg)
                            .border(1.dp, colors.chipBorder.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        IconButton(
                            onClick = { zoom = (zoom + 0.25f).coerceAtMost(2.5f) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Zoom in", tint = persona.primaryAccent, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { zoom = (zoom - 0.25f).coerceAtLeast(0.5f) },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", tint = persona.primaryAccent, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { zoom = 1f },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Reset zoom", tint = WaifuThemeTokens.InkSecondary, modifier = Modifier.size(16.dp))
                        }
                        Text(
                            text = "${(zoom * 100).roundToInt()}%",
                            color = WaifuThemeTokens.InkSecondary,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(bottom = 6.dp),
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(filteredNodes, key = { it.id }) { node ->
                            MatrixNodeRow(node = node, accentColor = nodeColor(node.category, persona), onClick = { onNodeClick(node) })
                        }
                    }
                }

                // Bottom quick actions: + NOTE / + DECISION
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    QuickActionPill(
                        label = "+ NOTE",
                        background = persona.primaryAccent,
                        textColor = Color.Black,
                        onClick = onAddNote,
                    )
                    QuickActionPill(
                        label = "+ DECISION",
                        background = colors.emphasis,
                        textColor = Color.Black,
                        onClick = onAddDecision,
                    )
                }
            }
        }
    }
}

@Composable
private fun GraphCanvasView(
    nodes: List<BrainGraphNode>,
    zoom: Float,
    selectedNodeId: String?,
    accentColor: Color,
    secondaryRingColor: Color,
    onNodeSelect: (BrainGraphNode) -> Unit,
) {
    val nodeById = remember(nodes) { nodes.associateBy { it.id } }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val canvasWidth = maxWidth
        val canvasHeight = maxHeight

        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)

            // Concentric orbital rings
            listOf(0.28f, 0.48f, 0.68f).forEachIndexed { idx, factor ->
                val ringColor = if (idx == 1) secondaryRingColor.copy(alpha = 0.24f)
                else accentColor.copy(alpha = 0.18f)
                drawCircle(
                    color = ringColor,
                    radius = size.minDimension * factor * zoom,
                    center = center,
                    style = Stroke(width = 1.dp.toPx(), pathEffect = dash),
                )
            }

            // Thin radial links from central CORE hub to each node
            nodes.forEach { node ->
                val pos = Offset(
                    x = center.x + (node.xFraction - 0.5f) * size.width * 0.8f * zoom,
                    y = center.y + (node.yFraction - 0.5f) * size.height * 0.8f * zoom,
                )
                drawLine(
                    color = accentColor.copy(alpha = 0.18f),
                    start = center,
                    end = pos,
                    strokeWidth = 0.8.dp.toPx(),
                )
            }

            // Central CORE hub node
            drawCircle(color = accentColor.copy(alpha = 0.20f), radius = 22.dp.toPx(), center = center)
            drawCircle(color = accentColor, radius = 14.dp.toPx(), center = center, style = Stroke(width = 1.8.dp.toPx()))
            drawCircle(color = accentColor, radius = 4.dp.toPx(), center = center)

            // Edges between linked nodes
            nodes.forEach { source ->
                val start = Offset(
                    x = center.x + (source.xFraction - 0.5f) * size.width * 0.8f * zoom,
                    y = center.y + (source.yFraction - 0.5f) * size.height * 0.8f * zoom,
                )
                source.linkedIds.forEach { targetId ->
                    val target = nodeById[targetId] ?: return@forEach
                    val end = Offset(
                        x = center.x + (target.xFraction - 0.5f) * size.width * 0.8f * zoom,
                        y = center.y + (target.yFraction - 0.5f) * size.height * 0.8f * zoom,
                    )
                    drawLine(
                        color = accentColor.copy(alpha = 0.35f),
                        start = start,
                        end = end,
                        strokeWidth = 1.2.dp.toPx(),
                    )
                }
            }

            // Nodes
            nodes.forEach { node ->
                val pos = Offset(
                    x = center.x + (node.xFraction - 0.5f) * size.width * 0.8f * zoom,
                    y = center.y + (node.yFraction - 0.5f) * size.height * 0.8f * zoom,
                )
                val color = when (node.category) {
                    BrainNodeCategory.DECISIONS -> WaifuThemeTokens.ZeroTwoPrimary
                    BrainNodeCategory.PROJECTS -> WaifuThemeTokens.AliceEmphasis
                    else -> accentColor
                }
                val isSelected = node.id == selectedNodeId
                drawCircle(color = color.copy(alpha = if (isSelected) 0.35f else 0.18f), radius = (if (isSelected) 22.dp else 16.dp).toPx(), center = pos)
                drawCircle(color = color, radius = (if (isSelected) 11.dp else 8.dp).toPx(), center = pos, style = Stroke(width = 2.dp.toPx()))
                drawCircle(color = color, radius = 3.dp.toPx(), center = pos)
            }
        }

        // Central CORE hub label
        Box(
            modifier = Modifier
                .offset(x = (canvasWidth / 2f) - 22.dp, y = (canvasHeight / 2f) + 18.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(LocalWaifuColors.current.panelBg)
                .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(999.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
        ) {
            Text(
                text = "CORE",
                color = accentColor,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp,
            )
        }

        // Title labels positioned beneath each orbital node (2-line wrap to avoid truncation)
        nodes.forEach { node ->
            val color = when (node.category) {
                BrainNodeCategory.DECISIONS -> WaifuThemeTokens.ZeroTwoPrimary
                BrainNodeCategory.PROJECTS -> WaifuThemeTokens.AliceEmphasis
                else -> accentColor
            }
            val isSelected = node.id == selectedNodeId
            val xDp = (canvasWidth / 2f) + (canvasWidth * 0.8f * zoom) * (node.xFraction - 0.5f)
            val yDp = (canvasHeight / 2f) + (canvasHeight * 0.8f * zoom) * (node.yFraction - 0.5f)
            val clampedX = (xDp - 56.dp).coerceIn(8.dp, (canvasWidth - 120.dp).coerceAtLeast(8.dp))
            val clampedY = (yDp + 18.dp).coerceIn(8.dp, (canvasHeight - 68.dp).coerceAtLeast(8.dp))
            Box(
                modifier = Modifier
                    .offset(x = clampedX, y = clampedY)
                    .widthIn(max = 112.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(LocalWaifuColors.current.panelBg)
                    .border(
                        1.dp,
                        if (isSelected) color else color.copy(alpha = 0.4f),
                        RoundedCornerShape(6.dp),
                    )
                    .clickable { onNodeSelect(node) }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
                Text(
                    text = node.title,
                    color = WaifuThemeTokens.InkPrimary,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Selectable node chips overlaid along the bottom-right for accessible tapping
        Row(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(start = 172.dp, end = 12.dp, bottom = 12.dp)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            nodes.take(6).forEach { node ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(LocalWaifuColors.current.panelBg)
                        .border(
                            1.dp,
                            if (node.id == selectedNodeId) accentColor else WaifuThemeTokens.GlassBorderLight,
                            RoundedCornerShape(8.dp),
                        )
                        .clickable { onNodeSelect(node) }
                        .padding(horizontal = 7.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = node.title,
                        color = WaifuThemeTokens.InkPrimary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(4.dp))
        }
    }
}

@Composable
private fun MatrixNodeRow(
    node: BrainGraphNode,
    accentColor: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(LocalWaifuColors.current.panelBg)
            .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accentColor),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = node.title,
                color = WaifuThemeTokens.InkPrimary,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (node.summary.isNotBlank()) {
                Text(
                    text = node.summary,
                    color = WaifuThemeTokens.InkSecondary,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = node.category.label,
            color = accentColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun QuickActionPill(
    label: String,
    background: Color,
    textColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = textColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
        )
    }
}

private fun nodeColor(category: BrainNodeCategory, persona: WaifuPersona): Color = when (category) {
    BrainNodeCategory.DECISIONS -> WaifuThemeTokens.ZeroTwoPrimary
    BrainNodeCategory.PROJECTS -> WaifuThemeTokens.AliceEmphasis
    else -> persona.primaryAccent
}
