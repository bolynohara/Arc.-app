package com.example.features.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.sports.FavoriteTeam
import com.example.core.sports.FavoriteTeamsStore
import com.example.core.sports.FootballMatch
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LocalLiquidGlassConfig
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.ensureReadableAccent

@Composable
internal fun FavoriteTeamsStrip(
    favorites: List<FavoriteTeam>,
    autoNotifyEnabled: Boolean,
    favoriteFilterActive: Boolean,
    onToggleFavoriteFilter: () -> Unit,
    onToggleAutoNotify: () -> Unit,
    onOpenPicker: () -> Unit,
    onRemoveTeam: (FavoriteTeam) -> Unit
) {
    val cs = MaterialTheme.colorScheme

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        tintColor = if (favorites.isNotEmpty()) WarningAmber.copy(alpha = 0.08f) else null,
        glowBorder = favorites.isNotEmpty(),
        padding = 12.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Star,
                    contentDescription = null,
                    tint = ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark),
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = if (favorites.isEmpty()) "Tim Favorit" else "Tim Favorit (${favorites.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = if (favorites.isEmpty()) {
                            "Pilih klub favorit untuk pengingat kick-off otomatis"
                        } else if (autoNotifyEnabled) {
                            "Notifikasi otomatis aktif 15 mnt sebelum main"
                        } else {
                            "Notifikasi otomatis dijeda"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onToggleAutoNotify,
                    modifier = Modifier.testTag("football_fav_autonotify_btn")
                ) {
                    Icon(
                        imageVector = if (autoNotifyEnabled) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                        contentDescription = if (autoNotifyEnabled) "Matikan notifikasi otomatis tim favorit" else "Aktifkan notifikasi otomatis tim favorit",
                        tint = if (autoNotifyEnabled) ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark) else cs.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .background(cs.primary.copy(alpha = 0.14f))
                        .border(0.8.dp, cs.primary.copy(alpha = 0.35f), CircleShape)
                        .clickable(onClick = onOpenPicker)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .testTag("football_fav_add_btn"),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Tambah tim favorit",
                            tint = cs.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Tim",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary
                        )
                    }
                }
            }
        }

        if (favorites.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(favorites, key = { it.key }) { team ->
                    val bg = if (favoriteFilterActive) WarningAmber.copy(alpha = 0.22f) else cs.surface.copy(alpha = 0.55f)
                    val border = if (favoriteFilterActive) WarningAmber.copy(alpha = 0.65f) else WarningAmber.copy(alpha = 0.35f)
                    Row(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(bg)
                            .border(0.8.dp, border, CircleShape)
                            .clickable(onClick = onToggleFavoriteFilter)
                            .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            .testTag("football_fav_chip_${team.key}"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Star,
                            contentDescription = null,
                            tint = ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = team.shortName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.onSurface,
                            maxLines = 1
                        )
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable { onRemoveTeam(team) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Hapus ${team.shortName} dari favorit",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FavoriteTeamsPickerDialog(
    favorites: List<FavoriteTeam>,
    matches: List<FootballMatch>,
    onToggleTeam: (FavoriteTeam) -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var query by remember { mutableStateOf("") }

    val availableTeams = remember(matches) {
        val map = LinkedHashMap<String, FavoriteTeam>()
        // Popular European clubs first
        FavoriteTeamsStore.POPULAR_TEAMS.forEach { t -> map[t.key] = t }
        // Merge teams discovered from live/loaded schedules
        matches.forEach { m ->
            listOf(m.home, m.away).forEach { team ->
                val key = FavoriteTeamsStore.normalizeKey(team.name.ifBlank { team.shortName })
                if (key.isNotEmpty() && !map.containsKey(key)) {
                    map[key] = FavoriteTeam(
                        key = key,
                        name = team.name.ifBlank { team.shortName },
                        shortName = team.shortName.ifBlank { team.name },
                        logoUrl = team.logoUrl,
                        leagueSlug = m.leagueSlug
                    )
                } else if (key.isNotEmpty() && map[key]?.logoUrl.isNullOrBlank() && team.logoUrl.isNotBlank()) {
                    val prev = map[key]!!
                    map[key] = prev.copy(logoUrl = team.logoUrl)
                }
            }
        }
        map.values.toList()
    }

    val filtered = remember(availableTeams, query, favorites) {
        val q = query.trim()
        val favKeys = favorites.map { it.key }.toSet()
        availableTeams
            .filter { q.isEmpty() || it.name.contains(q, true) || it.shortName.contains(q, true) }
            .sortedWith(
                compareByDescending<FavoriteTeam> { it.key in favKeys }
                    .thenBy { it.shortName }
            )
    }

    val favKeys = remember(favorites) { favorites.map { it.key }.toSet() }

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
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pilih Tim Favorit",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Text(
                            text = "Pengingat kick-off & gol aktif otomatis untuk klub pilihanmu",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("fav_picker_close_btn")) {
                        Icon(Icons.Rounded.Close, contentDescription = "Tutup")
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari nama klub (mis. Arsenal, Madrid)...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fav_picker_search_input")
                )

                // If search query doesn't match any listed team, let user add a custom club name
                val trimmed = query.trim()
                val exactMatch = availableTeams.any {
                    it.name.equals(trimmed, true) || it.shortName.equals(trimmed, true)
                }
                if (trimmed.length >= 3 && !exactMatch) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(cs.primary.copy(alpha = 0.12f))
                            .clickable {
                                val custom = FavoriteTeam(
                                    key = FavoriteTeamsStore.normalizeKey(trimmed),
                                    name = trimmed,
                                    shortName = trimmed
                                )
                                onToggleTeam(custom)
                                query = ""
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Tambahkan \"$trimmed\" sebagai tim favorit",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(filtered, key = { it.key }) { team ->
                        val isFav = team.key in favKeys
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isFav) WarningAmber.copy(alpha = 0.10f) else Color.Transparent)
                                .clickable { onToggleTeam(team) }
                                .padding(horizontal = 10.dp, vertical = 8.dp)
                                .testTag("fav_picker_item_${team.key}"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(if (isFav) WarningAmber.copy(alpha = 0.20f) else cs.primary.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = team.shortName.take(2).uppercase(),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isFav) ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark) else cs.primary
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = team.shortName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = cs.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (team.name != team.shortName) {
                                    Text(
                                        text = team.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Icon(
                                imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = if (isFav) "Hapus dari favorit" else "Jadikan favorit",
                                tint = if (isFav) ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark) else cs.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.14f))
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("fav_picker_done_btn")
                ) {
                    Text("Selesai (${favorites.size} favorit)")
                }
            }
        }
    }
}
