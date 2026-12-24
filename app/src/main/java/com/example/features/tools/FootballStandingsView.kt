package com.example.features.tools

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.widget.Toast
import com.example.core.sports.FavoriteTeam
import com.example.core.sports.FavoriteTeamsStore
import com.example.core.sports.FootballEngine
import com.example.core.sports.FootballMatch
import com.example.core.sports.GoogleFootballSync
import com.example.core.sports.LeagueStandingsTable
import com.example.core.sports.StandingRow
import com.example.core.sports.TeamRecentMatch
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.IncomeEmerald
import com.example.ui.theme.LiquidGlassBadge
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.accessibleOnAccent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun parseZoneColor(hex: String): Color {
    if (hex.isBlank()) return Color.Transparent
    val clean = hex.removePrefix("#")
    return runCatching {
        Color(android.graphics.Color.parseColor("#$clean"))
    }.getOrDefault(Color.Transparent)
}

private fun formatSyncClock(millis: Long): String {
    if (millis <= 0L) return "-"
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis))
}

private fun formatGd(gd: Int): String = if (gd > 0) "+$gd" else gd.toString()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FootballStandingsSection(
    table: LeagueStandingsTable,
    onRefresh: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current

    var viewMode by remember(table.leagueSlug) { mutableIntStateOf(0) } // 0 Ringkas, 1 Lengkap, 2 Performa
    var sortMode by remember(table.leagueSlug) { mutableIntStateOf(0) } // 0 Peringkat, 1 SG, 2 GM, 3 GK, 4 Menang
    var showFilter by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedRow by remember { mutableStateOf<StandingRow?>(null) }

    val displayedRows = remember(table.rows, sortMode, searchQuery) {
        val q = searchQuery.trim()
        val filtered = if (q.isEmpty()) table.rows else {
            table.rows.filter {
                it.teamName.contains(q, true) ||
                    it.shortName.contains(q, true) ||
                    it.abbreviation.contains(q, true)
            }
        }
        when (sortMode) {
            1 -> filtered.sortedWith(compareByDescending<StandingRow> { it.goalDiff }.thenByDescending { it.points })
            2 -> filtered.sortedWith(compareByDescending<StandingRow> { it.goalsFor }.thenByDescending { it.points })
            3 -> filtered.sortedWith(compareBy<StandingRow> { it.goalsAgainst }.thenByDescending { it.played })
            4 -> filtered.sortedWith(compareByDescending<StandingRow> { it.wins }.thenByDescending { it.points })
            else -> filtered.sortedBy { it.rank }
        }
    }

    val leader = remember(table.rows) { table.rows.firstOrNull() }
    val runnerUp = remember(table.rows) { table.rows.getOrNull(1) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("football_standings_section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 1) League & Sync Status Header Card
        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = table.leagueName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (table.liveMatchCount > 0) {
                            LiquidGlassBadge(
                                text = "LIVE (${table.liveMatchCount})",
                                color = ExpenseRose
                            )
                        }
                    }
                    val meta = buildString {
                        if (table.seasonLabel.isNotBlank()) append(table.seasonLabel)
                        if (isNotEmpty()) append(" • ")
                        append("Sinkron ${formatSyncClock(table.syncedAtMillis)}")
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = {
                            showFilter = !showFilter
                            if (!showFilter) searchQuery = ""
                        },
                        modifier = Modifier.testTag("standings_search_toggle")
                    ) {
                        Icon(
                            imageVector = if (showFilter) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Cari klub"
                        )
                    }
                    IconButton(
                        onClick = {
                            val url = GoogleFootballSync.buildGoogleSearchUrl(
                                GoogleFootballSync.buildGoogleLeagueQuery(table.leagueSlug, mode = "klasemen")
                            )
                            GoogleFootballSync.openInBrowser(context, url)
                        },
                        modifier = Modifier.testTag("standings_google_verify_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = "Verifikasi klasemen di Google",
                            tint = cs.primary
                        )
                    }
                }
            }
        }

        // Optional Search Input
        if (showFilter) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari nama klub di klasemen...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("standings_search_input")
            )
        }

        // 2) Leader / Title Race Compact Banner
        if (leader != null && searchQuery.isBlank() && sortMode == 0) {
            val gap = if (runnerUp != null) leader.points - runnerUp.points else 0
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                tintColor = IncomeEmerald,
                padding = 12.dp,
                onClick = { selectedRow = leader }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StandingTeamLogo(logoUrl = leader.logoUrl, fallback = leader.shortName, size = 38.dp)
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = WarningAmber, modifier = Modifier.size(14.dp))
                            Text(
                                text = "Pemuncak Klasemen",
                                style = MaterialTheme.typography.labelSmall,
                                color = IncomeEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = leader.teamName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val gapText = when {
                            runnerUp == null -> "${leader.played} laga"
                            gap == 0 -> "Sama poin dengan ${runnerUp.shortName}"
                            else -> "Unggul +$gap poin atas ${runnerUp.shortName}"
                        }
                        Text(
                            text = "$gapText • SG ${formatGd(leader.goalDiff)} • ${String.format(Locale.US, "%.2f", leader.ppg)} PPG",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = leader.points.toString(),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = IncomeEmerald
                        )
                        Text(
                            text = "POIN",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                            color = cs.onSurfaceVariant,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 3) View Mode Selector (Ringkas / Lengkap / Performa)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(cs.onSurface.copy(alpha = 0.06f))
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            val modes = listOf(
                "Ringkas" to "standings_mode_compact",
                "Lengkap" to "standings_mode_full",
                "Performa" to "standings_mode_form"
            )
            modes.forEachIndexed { idx, (label, tag) ->
                val selected = viewMode == idx
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(11.dp))
                        .background(if (selected) cs.primary else Color.Transparent)
                        .clickable { viewMode = idx }
                        .padding(vertical = 8.dp)
                        .testTag(tag),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }

        // 4) Sort Chips
        val sortOptions = listOf(
            "Peringkat",
            "Selisih Gol",
            "Gol (GM)",
            "Defensif (GK)",
            "Menang"
        )
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(sortOptions) { idx, label ->
                FilterChip(
                    selected = sortMode == idx,
                    onClick = { sortMode = idx },
                    label = { Text(label, maxLines = 1) },
                    modifier = Modifier.testTag("standings_sort_$idx")
                )
            }
        }

        // 5) Standings Table Card
        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 10.dp) {
            if (displayedRows.isEmpty()) {
                Text(
                    text = "Tidak ada klub yang cocok dengan pencarian \"$searchQuery\".",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    textAlign = TextAlign.Center
                )
            } else {
                val favoriteTeams by FavoriteTeamsStore.favorites.collectAsStateWithLifecycle()
                when (viewMode) {
                    0 -> CompactStandingsTable(
                        rows = displayedRows,
                        favorites = favoriteTeams,
                        onRowClick = { selectedRow = it }
                    )
                    1 -> FullStandingsTable(
                        rows = displayedRows,
                        favorites = favoriteTeams,
                        onRowClick = { selectedRow = it }
                    )
                    else -> FormStandingsTable(
                        rows = displayedRows,
                        favorites = favoriteTeams,
                        onRowClick = { selectedRow = it }
                    )
                }
            }
        }

        // 6) Legend Card (Qualification & Relegation Zones + Column abbreviations)
        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (table.zones.isNotEmpty()) {
                    Text(
                        text = "Keterangan Zona Klasemen",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        table.zones.forEach { z ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(parseZoneColor(z.colorHex))
                                )
                                Text(
                                    text = z.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))
                }
                Text(
                    text = "M: Main • Mn: Menang • S: Seri • K: Kalah • GM: Gol Masuk • GK: Gol Kebobolan • SG: Selisih Gol • P: Poin • PPG: Poin/Laga. Ketuk klub untuk detail & jadwal.",
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 14.sp),
                    color = cs.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Sumber: Sinkron online resmi",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = cs.primary
                    )
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onRefresh)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("standings_sync_footer_btn"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, tint = cs.primary, modifier = Modifier.size(14.dp))
                        Text("Sinkron", style = MaterialTheme.typography.labelSmall, color = cs.primary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    selectedRow?.let { row ->
        val teamKey = row.teamId.ifBlank { row.shortName.lowercase(Locale.US) }
        val recents = table.recentTeamMatches[teamKey].orEmpty()
        val nextMatch = table.nextTeamMatch[teamKey]
        StandingTeamDetailDialog(
            row = row,
            leagueName = table.leagueName,
            leagueSlug = table.leagueSlug,
            recentMatches = recents,
            nextMatch = nextMatch,
            onDismiss = { selectedRow = null }
        )
    }
}

@Composable
private fun CompactStandingsTable(
    rows: List<StandingRow>,
    favorites: List<FavoriteTeam>,
    onRowClick: (StandingRow) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("#", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
        Text("Klub", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text("M", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
        Text("Mn-S-K", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(58.dp))
        Text("SG", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(32.dp))
        Text("P", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(30.dp))
    }
    HorizontalDivider(modifier = Modifier.padding(vertical = 3.dp), color = cs.outlineVariant.copy(alpha = 0.4f))

    rows.forEachIndexed { idx, row ->
        val zoneColor = parseZoneColor(row.zoneColorHex)
        val gdColor = when {
            row.goalDiff > 0 -> IncomeEmerald
            row.goalDiff < 0 -> ExpenseRose
            else -> cs.onSurfaceVariant
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .minimumInteractiveComponentSize()
                .clip(RoundedCornerShape(10.dp))
                .background(if (row.isPlayingLive) ExpenseRose.copy(alpha = 0.08f) else Color.Transparent)
                .clickable { onRowClick(row) }
                .padding(horizontal = 4.dp, vertical = 7.dp)
                .testTag("standing_row_${row.rank}"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(22.dp)
                    .clip(CircleShape)
                    .background(zoneColor)
            )
            Text(
                text = row.rank.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(22.dp)
            )
            StandingTeamLogo(logoUrl = row.logoUrl, fallback = row.shortName, size = 21.dp)
            Spacer(Modifier.width(7.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = row.shortName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    val isFav = FavoriteTeamsStore.isTeamFavorite(row.teamName, favorites) ||
                        FavoriteTeamsStore.isTeamFavorite(row.shortName, favorites)
                    if (isFav) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Tim favorit",
                            tint = WarningAmber,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                    if (row.isPlayingLive) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(ExpenseRose)
                        )
                    }
                }
                if (row.isPlayingLive && row.liveScoreText.isNotBlank()) {
                    Text(
                        text = "LIVE ${row.liveScoreText}",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = ExpenseRose,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = row.played.toString(),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(26.dp)
            )
            Text(
                text = "${row.wins}-${row.draws}-${row.losses}",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(58.dp),
                maxLines = 1
            )
            Text(
                text = formatGd(row.goalDiff),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = gdColor,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(32.dp)
            )
            Text(
                text = row.points.toString(),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = cs.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.width(30.dp)
            )
        }
        if (idx < rows.lastIndex) {
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.16f))
        }
    }
}

@Composable
private fun FullStandingsTable(
    rows: List<StandingRow>,
    favorites: List<FavoriteTeam>,
    onRowClick: (StandingRow) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
    ) {
        // Header row
        Row(
            modifier = Modifier
                .width(590.dp)
                .padding(horizontal = 4.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("#", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(26.dp))
            Text("Klub", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, modifier = Modifier.width(136.dp))
            Text("M", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(30.dp))
            Text("Mn", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(30.dp))
            Text("S", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp))
            Text("K", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp))
            Text("GM", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
            Text("GK", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
            Text("SG", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(36.dp))
            Text("P", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
            Text("PPG", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(42.dp))
            Text("5 Laga", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(114.dp))
        }
        HorizontalDivider(
            modifier = Modifier
                .width(590.dp)
                .padding(vertical = 3.dp),
            color = cs.outlineVariant.copy(alpha = 0.4f)
        )

        rows.forEachIndexed { idx, row ->
            val zoneColor = parseZoneColor(row.zoneColorHex)
            val gdColor = when {
                row.goalDiff > 0 -> IncomeEmerald
                row.goalDiff < 0 -> ExpenseRose
                else -> cs.onSurfaceVariant
            }
            Row(
                modifier = Modifier
                    .width(590.dp)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (row.isPlayingLive) ExpenseRose.copy(alpha = 0.08f) else Color.Transparent)
                    .clickable { onRowClick(row) }
                    .padding(horizontal = 4.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(22.dp)
                        .clip(CircleShape)
                        .background(zoneColor)
                )
                Text(row.rank.toString(), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.onSurface, textAlign = TextAlign.Center, modifier = Modifier.width(23.dp))
                Row(
                    modifier = Modifier.width(136.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StandingTeamLogo(logoUrl = row.logoUrl, fallback = row.shortName, size = 20.dp)
                    val isFav = FavoriteTeamsStore.isTeamFavorite(row.teamName, favorites) ||
                        FavoriteTeamsStore.isTeamFavorite(row.shortName, favorites)
                    Text(
                        text = row.shortName,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (isFav) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = "Tim favorit",
                            tint = WarningAmber,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
                Text(row.played.toString(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(30.dp))
                Text(row.wins.toString(), style = MaterialTheme.typography.bodySmall, color = IncomeEmerald, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.width(30.dp))
                Text(row.draws.toString(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp))
                Text(row.losses.toString(), style = MaterialTheme.typography.bodySmall, color = ExpenseRose, textAlign = TextAlign.Center, modifier = Modifier.width(28.dp))
                Text(row.goalsFor.toString(), style = MaterialTheme.typography.bodySmall, color = cs.onSurface, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
                Text(row.goalsAgainst.toString(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
                Text(formatGd(row.goalDiff), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = gdColor, textAlign = TextAlign.Center, modifier = Modifier.width(36.dp))
                Text(row.points.toString(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = cs.onSurface, textAlign = TextAlign.Center, modifier = Modifier.width(34.dp))
                Text(String.format(Locale.US, "%.2f", row.ppg), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.width(42.dp))
                FormBadgesRow(form = row.recentForm, modifier = Modifier.width(114.dp), centered = true)
            }
            if (idx < rows.lastIndex) {
                HorizontalDivider(modifier = Modifier.width(590.dp), color = cs.outlineVariant.copy(alpha = 0.16f))
            }
        }
    }
}

@Composable
private fun FormStandingsTable(
    rows: List<StandingRow>,
    favorites: List<FavoriteTeam>,
    onRowClick: (StandingRow) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    rows.forEachIndexed { idx, row ->
        val total = row.played.coerceAtLeast(1).toFloat()
        val wFrac = (row.wins / total).coerceAtLeast(if (row.wins > 0) 0.05f else 0f)
        val dFrac = (row.draws / total).coerceAtLeast(if (row.draws > 0) 0.05f else 0f)
        val lFrac = (row.losses / total).coerceAtLeast(if (row.losses > 0) 0.05f else 0f)

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { onRowClick(row) }
                .padding(horizontal = 4.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(22.dp)
                        .clip(CircleShape)
                        .background(parseZoneColor(row.zoneColorHex))
                )
                Text(
                    text = row.rank.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.width(20.dp)
                )
                StandingTeamLogo(logoUrl = row.logoUrl, fallback = row.shortName, size = 20.dp)
                Column(modifier = Modifier.weight(1f)) {
                    val isFav = FavoriteTeamsStore.isTeamFavorite(row.teamName, favorites) ||
                        FavoriteTeamsStore.isTeamFavorite(row.shortName, favorites)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = row.shortName,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (isFav) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = "Tim favorit",
                                tint = WarningAmber,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                    Text(
                        text = "${row.goalsFor}:${row.goalsAgainst} (${formatGd(row.goalDiff)}) • ${row.points} poin",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = cs.onSurfaceVariant
                    )
                }
                FormBadgesRow(form = row.recentForm)
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 30.dp)
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(cs.onSurface.copy(alpha = 0.07f)),
                horizontalArrangement = Arrangement.spacedBy(1.5.dp)
            ) {
                if (wFrac > 0f) Box(modifier = Modifier.weight(wFrac).fillMaxHeight().background(IncomeEmerald))
                if (dFrac > 0f) Box(modifier = Modifier.weight(dFrac).fillMaxHeight().background(WarningAmber))
                if (lFrac > 0f) Box(modifier = Modifier.weight(lFrac).fillMaxHeight().background(ExpenseRose))
            }
        }
        if (idx < rows.lastIndex) {
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.16f))
        }
    }
}

@Composable
private fun FormBadgesRow(
    form: List<String>,
    modifier: Modifier = Modifier,
    centered: Boolean = false
) {
    Row(
        modifier = modifier,
        horizontalArrangement = if (centered) Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (form.isEmpty()) {
            Text(
                text = "-",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            form.takeLast(5).forEach { code ->
                val (bg, label) = when (code) {
                    "W" -> IncomeEmerald to "M"
                    "L" -> ExpenseRose to "K"
                    else -> WarningAmber to "S"
                }
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(bg),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        fontWeight = FontWeight.Bold,
                        color = accessibleOnAccent(bg)
                    )
                }
            }
        }
    }
}

@Composable
private fun StandingTeamLogo(logoUrl: String, fallback: String, size: Dp) {
    val cs = MaterialTheme.colorScheme
    val logo by produceState<ImageBitmap?>(initialValue = null, key1 = logoUrl) {
        value = FootballEngine.loadTeamLogo(logoUrl)
    }
    val innerPad = (size * 0.13f).coerceAtLeast(2.dp)
    val fontSize = when {
        size <= 22.dp -> 7.5.sp
        size <= 28.dp -> 8.5.sp
        else -> 11.sp
    }
    val monogram = remember(fallback) {
        val clean = fallback.trim()
        val parts = clean.split(Regex("\\s+")).filter { it.isNotBlank() }
        when {
            parts.size >= 2 -> parts.take(2).joinToString("") { it.take(1) }.uppercase()
            clean.length >= 2 -> clean.take(2).uppercase()
            else -> clean.take(1).uppercase()
        }
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (logo != null) Color.White.copy(alpha = 0.95f) else cs.primary.copy(alpha = 0.16f))
            .border(
                width = 0.75.dp,
                color = if (logo != null) cs.outlineVariant.copy(alpha = 0.30f) else cs.primary.copy(alpha = 0.28f),
                shape = CircleShape
            )
            .padding(if (logo != null) innerPad else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        if (logo != null) {
            Image(
                bitmap = logo!!,
                contentDescription = fallback,
                modifier = Modifier.size(size - innerPad * 2),
                contentScale = ContentScale.Fit
            )
        } else {
            Text(
                text = monogram,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = fontSize),
                color = cs.primary,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun StandingTeamDetailDialog(
    row: StandingRow,
    leagueName: String,
    leagueSlug: String = "",
    recentMatches: List<TeamRecentMatch>,
    nextMatch: FootballMatch?,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val favorites by FavoriteTeamsStore.favorites.collectAsStateWithLifecycle()
    val isFav = FavoriteTeamsStore.isTeamFavorite(row.teamName, favorites) ||
        FavoriteTeamsStore.isTeamFavorite(row.shortName, favorites)
    val zoneColor = parseZoneColor(row.zoneColorHex).takeIf { it != Color.Transparent } ?: cs.primary
    val winRate = if (row.played > 0) (row.wins * 100) / row.played else 0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp),
            shape = RoundedCornerShape(24.dp),
            color = cs.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StandingTeamLogo(logoUrl = row.logoUrl, fallback = row.teamName, size = 44.dp)
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "#${row.rank} ${row.teamName}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (row.noteDescription.isNotBlank()) "$leagueName • ${row.noteDescription}" else leagueName,
                            style = MaterialTheme.typography.labelSmall,
                            color = zoneColor,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(
                        onClick = {
                            val added = FavoriteTeamsStore.toggleFavorite(
                                context = context,
                                name = row.teamName,
                                shortName = row.shortName,
                                logoUrl = row.logoUrl,
                                leagueSlug = leagueSlug
                            )
                            Toast.makeText(
                                context,
                                if (added) "${row.shortName} difavoritkan • notifikasi kick-off aktif" else "${row.shortName} dihapus dari Favorit",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.testTag("team_detail_fav_btn")
                    ) {
                        Icon(
                            imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = if (isFav) "Hapus dari tim favorit" else "Tambahkan ke tim favorit",
                            tint = if (isFav) WarningAmber else cs.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("team_detail_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                    }
                }

                if (row.isPlayingLive && row.liveScoreText.isNotBlank()) {
                    LiquidGlassBadge(
                        text = "SEDANG BERMAIN LIVE: ${row.liveScoreText}",
                        color = ExpenseRose
                    )
                }

                // KPI Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TeamMetricBox("Poin", row.points.toString(), cs.primary, Modifier.weight(1f))
                    TeamMetricBox("Main", row.played.toString(), cs.onSurface, Modifier.weight(1f))
                    TeamMetricBox("SG", formatGd(row.goalDiff), if (row.goalDiff >= 0) IncomeEmerald else ExpenseRose, Modifier.weight(1f))
                    TeamMetricBox("PPG", String.format(Locale.US, "%.2f", row.ppg), cs.secondary, Modifier.weight(1f))
                }

                // Record details
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 12.dp) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Rekor Musim (Mn - S - K)", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Text("${row.wins} - ${row.draws} - ${row.losses} ($winRate% menang)", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.onSurface)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Gol Masuk / Kebobolan", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Text("${row.goalsFor} / ${row.goalsAgainst}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.onSurface)
                        }
                        if (row.homeRecord.isNotBlank() || row.awayRecord.isNotBlank()) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("Kandang / Tandang", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                Text("${row.homeRecord.ifBlank { "-" }} • ${row.awayRecord.ifBlank { "-" }}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                            }
                        }
                        if (row.recentForm.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Performa 5 Laga Terakhir", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                                FormBadgesRow(form = row.recentForm)
                            }
                        }
                    }
                }

                // Next fixture
                if (nextMatch != null) {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), tintColor = cs.primary, padding = 12.dp) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Laga Berikutnya", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.primary)
                            Text(
                                text = "${nextMatch.home.shortName} vs ${nextMatch.away.shortName}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface
                            )
                            Text(
                                text = FootballEngine.formatFullDateLocal(nextMatch.kickoffMillis) +
                                    if (nextMatch.venue.isNotBlank()) " • ${nextMatch.venue}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }

                // Recent matches list
                if (recentMatches.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Hasil Pertemuan Terkini", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.onSurface)
                        recentMatches.forEachIndexed { idx, rm ->
                            val badgeColor = when (rm.result) {
                                "W" -> IncomeEmerald
                                "L" -> ExpenseRose
                                else -> WarningAmber
                            }
                            val badgeTxt = when (rm.result) {
                                "W" -> "M"
                                "L" -> "K"
                                else -> "S"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(badgeColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(badgeTxt, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = accessibleOnAccent(badgeColor), fontWeight = FontWeight.Bold)
                                }
                                Text(
                                    text = "${if (rm.isHome) "vs" else "@"} ${rm.opponent}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = FootballEngine.formatShortDateLocal(rm.dateMillis),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = cs.onSurfaceVariant
                                )
                                Text(
                                    text = rm.scoreText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface
                                )
                            }
                            if (idx < recentMatches.lastIndex) {
                                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.16f))
                            }
                        }
                    }
                }

                Button(
                    onClick = {
                        GoogleFootballSync.openInBrowser(
                            context,
                            GoogleFootballSync.buildTeamGoogleUrl(row.teamName, leagueName)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("team_detail_google_btn")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Cek Data Terbaru di Google")
                }
            }
        }
    }
}

@Composable
private fun TeamMetricBox(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(cs.onSurface.copy(alpha = 0.05f))
            .border(0.75.dp, cs.outlineVariant.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = accent)
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = cs.onSurfaceVariant)
    }
}
