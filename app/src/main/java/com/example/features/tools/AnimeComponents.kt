package com.example.features.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.anime.MalAnimeItem
import com.example.core.anime.MalMangaItem
import com.example.ui.theme.LiquidGlassBadge
import com.example.ui.theme.LiquidGlassCard
import java.util.Locale

@Composable
internal fun MalRankBadge(
    rankPosition: Int,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val bgColor = when (rankPosition) {
        1 -> Color(0xFFF59E0B)
        2 -> Color(0xFF94A3B8)
        3 -> Color(0xFFD97706)
        else -> cs.primary.copy(alpha = 0.88f)
    }
    val fgColor = if (rankPosition in 1..3) Color(0xFF0F172A) else cs.onPrimary
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(bottomEnd = 10.dp))
            .background(bgColor)
            .padding(horizontal = 6.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "#$rankPosition",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            color = fgColor
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AnimeItemCard(
    anime: MalAnimeItem,
    showQuickIncrement: Boolean,
    rankingPosition: Int? = null,
    showBroadcast: Boolean = false,
    onClick: () -> Unit,
    onQuickIncrementEp: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mal_anime_card_${anime.id}"),
        padding = 12.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .height(96.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.surfaceVariant.copy(alpha = 0.65f))
            ) {
                if (!anime.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = anime.imageUrl,
                        contentDescription = "Poster ${anime.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                }
                if (rankingPosition != null && rankingPosition > 0) {
                    MalRankBadge(
                        rankPosition = rankingPosition,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = anime.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (anime.meanScore != null && anime.meanScore > 0.0) {
                        LiquidGlassBadge(
                            text = String.format(Locale.US, "%.2f", anime.meanScore),
                            color = Color(0xFFF59E0B),
                            icon = Icons.Rounded.Star
                        )
                    }
                    if (rankingPosition == null && anime.rank != null && anime.rank > 0) {
                        LiquidGlassBadge(text = "#${anime.rank}", color = cs.primary)
                    }
                    if (anime.displayMediaType.isNotBlank()) {
                        LiquidGlassBadge(text = anime.displayMediaType, color = cs.secondary)
                    }
                    if (showBroadcast && !anime.displayBroadcast.isNullOrBlank()) {
                        LiquidGlassBadge(
                            text = anime.displayBroadcast ?: "",
                            color = cs.tertiary,
                            icon = Icons.Rounded.Schedule
                        )
                    }
                }
                val epLabel = if (anime.numEpisodes > 0) "${anime.numEpisodes} Ep" else "Ep ?"
                val statusLabel = anime.displayAiringStatus.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                val broadcastHint = if (!showBroadcast && !anime.displayBroadcast.isNullOrBlank()) {
                    " • ${anime.displayBroadcast}"
                } else ""
                Text(
                    text = "$epLabel$statusLabel$broadcastHint",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                anime.myListStatus?.let { st ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val userProgress = if (anime.numEpisodes > 0) {
                            "${st.status.label} • ${st.numEpisodesWatched}/${anime.numEpisodes}"
                        } else {
                            "${st.status.label} • Ep ${st.numEpisodesWatched}"
                        }
                        Text(
                            text = userProgress + if (st.score > 0) " • ★${st.score}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (showQuickIncrement && (anime.numEpisodes == 0 || st.numEpisodesWatched < anime.numEpisodes)) {
                            Surface(
                                onClick = onQuickIncrementEp,
                                shape = RoundedCornerShape(10.dp),
                                color = cs.primary.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("mal_quick_ep_${anime.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "Tambah 1 episode",
                                        tint = cs.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        "1 Ep",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.primary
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MangaItemCard(
    manga: MalMangaItem,
    showQuickIncrement: Boolean,
    rankingPosition: Int? = null,
    onClick: () -> Unit,
    onQuickIncrementCh: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mal_manga_card_${manga.id}"),
        padding = 12.dp,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Box(
                modifier = Modifier
                    .width(68.dp)
                    .height(96.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(cs.surfaceVariant.copy(alpha = 0.65f))
            ) {
                if (!manga.imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = manga.imageUrl,
                        contentDescription = "Sampul ${manga.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize()
                    )
                }
                if (rankingPosition != null && rankingPosition > 0) {
                    MalRankBadge(
                        rankPosition = rankingPosition,
                        modifier = Modifier.align(Alignment.TopStart)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = manga.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (manga.meanScore != null && manga.meanScore > 0.0) {
                        LiquidGlassBadge(
                            text = String.format(Locale.US, "%.2f", manga.meanScore),
                            color = Color(0xFFF59E0B),
                            icon = Icons.Rounded.Star
                        )
                    }
                    if (rankingPosition == null && manga.rank != null && manga.rank > 0) {
                        LiquidGlassBadge(text = "#${manga.rank}", color = cs.primary)
                    }
                    if (manga.displayMediaType.isNotBlank()) {
                        LiquidGlassBadge(text = manga.displayMediaType, color = cs.secondary)
                    }
                }
                val chLabel = if (manga.numChapters > 0) "${manga.numChapters} Ch" else "Ch ?"
                val volLabel = if (manga.numVolumes > 0) " • ${manga.numVolumes} Vol" else ""
                val statusLabel = manga.displayPublishingStatus.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
                Text(
                    text = "$chLabel$volLabel$statusLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (manga.authors.isNotEmpty() && manga.myListStatus == null) {
                    Text(
                        text = manga.authors.joinToString(", "),
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                manga.myListStatus?.let { st ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val userProgress = if (manga.numChapters > 0) {
                            "${st.status.label} • ${st.numChaptersRead}/${manga.numChapters}"
                        } else {
                            "${st.status.label} • Ch ${st.numChaptersRead}"
                        }
                        Text(
                            text = userProgress + if (st.score > 0) " • ★${st.score}" else "",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = cs.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (showQuickIncrement && (manga.numChapters == 0 || st.numChaptersRead < manga.numChapters)) {
                            Surface(
                                onClick = onQuickIncrementCh,
                                shape = RoundedCornerShape(10.dp),
                                color = cs.primary.copy(alpha = 0.14f),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("mal_quick_ch_${manga.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Add,
                                        contentDescription = "Tambah 1 chapter",
                                        tint = cs.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        "1 Ch",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.primary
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
