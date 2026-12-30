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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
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
import com.phoesai.waifuagent.ui.theme.WaifuGridBackdrop
import com.phoesai.waifuagent.ui.theme.WaifuPersona
import com.phoesai.waifuagent.ui.theme.WaifuThemeTokens
import com.phoesai.waifuagent.ui.theme.liquidGlass

/** A saved favorite, bookmark, or recently opened page entry. */
data class BrowserPageEntry(
    val id: String,
    val title: String,
    val url: String,
)

/**
 * Built-in Browser Start Page (Frontend Backlog — Task F1.4).
 *
 * Clean Cyber OLED start screen using shared [WaifuGridBackdrop], [WaifuThemeTokens],
 * and [Modifier.liquidGlass]:
 * - Top bar (`Back`, `Browser`, `Downloads`, `More`).
 * - Search / URL input pill with keyboard Go action.
 * - Three structured sections: `Favorites` (`+ Add` tile), `Bookmarks`, and `Recently opened`.
 * - Honest empty states — never invents fake bookmarks or browsing history.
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
    searchEngineLabel: String = "Search with Google",
    onBack: () -> Unit = {},
    onDownloadsClick: () -> Unit = {},
    onMoreClick: () -> Unit = {},
    onAddFavoriteClick: () -> Unit = {},
    onEntryClick: (BrowserPageEntry) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val accent = persona.primaryAccent

    WaifuGridBackdrop(modifier = modifier, primaryGlow = accent) {
        Column(
            modifier = Modifier
                .fillMaxSize()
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
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = WaifuThemeTokens.InkPrimary,
                        )
                    }
                    Text(
                        text = "Browser",
                        color = WaifuThemeTokens.InkPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDownloadsClick) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Downloads",
                            tint = WaifuThemeTokens.InkPrimary,
                        )
                    }
                    IconButton(onClick = onMoreClick) {
                        Icon(
                            imageVector = Icons.Rounded.MoreHoriz,
                            contentDescription = "More options",
                            tint = WaifuThemeTokens.InkPrimary,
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
                        .liquidGlass(accentColor = accent, cornerRadius = 25.dp)
                        .padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = null,
                        tint = WaifuThemeTokens.InkSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Search or type a URL",
                                color = WaifuThemeTokens.InkSecondary,
                                fontSize = 15.sp,
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = onQueryChange,
                            singleLine = true,
                            textStyle = TextStyle(color = WaifuThemeTokens.InkPrimary, fontSize = 15.sp),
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
                    color = WaifuThemeTokens.InkMuted,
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
                                .liquidGlass(accentColor = accent, cornerRadius = 16.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add favorite",
                                tint = WaifuThemeTokens.InkPrimary,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Text(
                            text = "Add",
                            color = WaifuThemeTokens.InkSecondary,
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
                .liquidGlass(accentColor = accent, cornerRadius = 16.dp),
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
            color = WaifuThemeTokens.InkSecondary,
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
            .liquidGlass(accentColor = accent, cornerRadius = 14.dp),
    ) {
        if (entries.isEmpty()) {
            Text(
                text = emptyText,
                color = WaifuThemeTokens.InkSecondary,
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
                            color = WaifuThemeTokens.InkPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = entry.url,
                            color = WaifuThemeTokens.InkMuted,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (index < entries.lastIndex) {
                    HorizontalDivider(color = WaifuThemeTokens.GlassBorderLight.copy(alpha = 0.25f))
                }
            }
        }
    }
}
