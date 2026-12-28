package com.phoesai.waifuagent.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.phoesai.waifuagent.ui.theme.WaifuPersona

private val BrowserOledBg = Color(0xFF05070D)
private val BrowserSurfaceGlass = Color(0xCC0B1120)
private val BrowserBorderLight = Color(0x33FFFFFF)
private val BrowserInkPrimary = Color(0xFFF1F5F9)
private val BrowserInkSecondary = Color(0xFF94A3B8)
private val BrowserInkMuted = Color(0xFF64748B)

/** A saved favorite, bookmark, or recently opened page entry. */
data class BrowserPageEntry(
    val id: String,
    val title: String,
    val url: String,
)

/**
 * Built-in Browser Start Page (Frontend Backlog — Task F1.4).
 *
 * Clean Cyber OLED start screen with:
 * - Top bar (`Back`, `Browser`, `Downloads`, `More`).
 * - Search / URL input pill with keyboard Go action.
 * - Three structured sections: `Favorites` (`+ Add` tile), `Bookmarks`, and `Recently opened`.
 * - Honest empty states — never invents fake bookmarks or browsing history.
 *
 * Self-contained with zero dependency on unmerged theme PRs so CI builds cleanly on `main`.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowserStartScreen(
    persona: WaifuPersona,
    query: String,
    onQueryChange: (String) -> Unit,
    onSubmitQuery: (String) -> Unit,
    favorites: List<BrowserPageEntry> = emptyList(),
    bookmarks: List<BrowserPageEntry> = emptyList(),
    recentlyOpened: List<BrowserPageEntry> = emptyList(),
    searchEngineLabel: String = "Search with Bing",
    onBack: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onMoreClick: () -> Unit = {},
    onAddFavoriteClick: () -> Unit = {},
    onEntryClick: (BrowserPageEntry) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = persona.primaryAccent

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(BrowserOledBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Top bar: Back, title, Downloads, More
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = BrowserInkPrimary,
                    )
                }
                Text(
                    text = "Browser",
                    color = BrowserInkPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDownloadsClick) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Downloads",
                        tint = BrowserInkPrimary,
                    )
                }
                IconButton(onClick = onMoreClick) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "More options",
                        tint = BrowserInkPrimary,
                    )
                }
            }
        }

        // Search or URL bar
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(RoundedCornerShape(25.dp))
                    .background(BrowserSurfaceGlass)
                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(25.dp))
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = BrowserInkSecondary,
                    modifier = Modifier.size(20.dp),
                )
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (query.isEmpty()) {
                        Text(
                            text = "Search or type a URL",
                            color = BrowserInkSecondary,
                            fontSize = 15.sp,
                        )
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = TextStyle(color = BrowserInkPrimary, fontSize = 15.sp),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            if (query.isNotBlank()) onSubmitQuery(query.trim())
                        }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            Text(
                text = searchEngineLabel,
                color = BrowserInkMuted,
                fontSize = 12.sp,
            )
        }

        // Section 1: Favorites (+ Add tile)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel(text = "FAVORITES", accent = accent)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                favorites.forEach { fav ->
                    FavoriteTile(
                        entry = fav,
                        accent = accent,
                        onClick = { onEntryClick(fav) },
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.clickable(onClick = onAddFavoriteClick),
                ) {
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(BrowserSurfaceGlass)
                            .border(1.dp, BrowserBorderLight, RoundedCornerShape(16.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Add favorite",
                            tint = BrowserInkPrimary,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Text(
                        text = "Add",
                        color = BrowserInkSecondary,
                        fontSize = 12.sp,
                    )
                }
            }
        }

        // Section 2: Bookmarks
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(text = "BOOKMARKS", accent = accent)
            PageEntryCard(
                entries = bookmarks,
                emptyText = "Open a page, then tap \"Add bookmark\" under \"More\".",
                accent = accent,
                onEntryClick = onEntryClick,
            )
        }

        // Section 3: Recently opened
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionLabel(text = "RECENTLY OPENED", accent = accent)
            PageEntryCard(
                entries = recentlyOpened,
                emptyText = "No pages opened yet.",
                accent = accent,
                onEntryClick = onEntryClick,
            )
        }

        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun SectionLabel(text: String, accent: Color) {
    Text(
        text = text,
        color = accent,
        fontSize = 11.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        letterSpacing = 1.sp,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun FavoriteTile(
    entry: BrowserPageEntry,
    accent: Color,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(BrowserSurfaceGlass)
                .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = entry.title.take(1).uppercase(),
                    color = accent,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Text(
            text = entry.title,
            color = BrowserInkSecondary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun PageEntryCard(
    entries: List<BrowserPageEntry>,
    emptyText: String,
    accent: Color,
    onEntryClick: (BrowserPageEntry) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(BrowserSurfaceGlass)
            .border(1.dp, BrowserBorderLight.copy(alpha = 0.6f), RoundedCornerShape(14.dp)),
    ) {
        if (entries.isEmpty()) {
            Text(
                text = emptyText,
                color = BrowserInkSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 18.dp),
            )
        } else {
            entries.forEachIndexed { index, entry ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onEntryClick(entry) }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Public,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.title,
                            color = BrowserInkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = entry.url,
                            color = BrowserInkMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (index < entries.lastIndex) {
                    HorizontalDivider(color = BrowserBorderLight.copy(alpha = 0.25f))
                }
            }
        }
    }
}
