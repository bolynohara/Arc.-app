package com.example.features.tools

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.anime.MalAnimeItem
import com.example.core.anime.MalAuthManager
import com.example.core.anime.MalEngine
import com.example.core.anime.MalWatchStatus
import com.example.ui.theme.LiquidGlassBadge
import com.example.ui.theme.LiquidGlassCard
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AnimeDetailSheet(
    item: MalAnimeItem,
    isLoggedIn: Boolean,
    isSaving: Boolean,
    onSaveStatus: (MalWatchStatus, Int, Int) -> Unit,
    onDeleteStatus: () -> Unit,
    onRequestLogin: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedStatus by remember(item.id, item.myListStatus) {
        mutableStateOf(item.myListStatus?.status ?: MalWatchStatus.WATCHING)
    }
    var selectedScore by remember(item.id, item.myListStatus) {
        mutableIntStateOf(item.myListStatus?.score ?: 0)
    }
    var watchedEps by remember(item.id, item.myListStatus) {
        mutableIntStateOf(item.myListStatus?.numEpisodesWatched ?: 0)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = cs.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header: Poster + Metadata
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .width(104.dp)
                        .height(148.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(cs.surfaceVariant.copy(alpha = 0.6f))
                ) {
                    if (!item.imageUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = item.imageUrl,
                            contentDescription = "Poster ${item.title}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        if (item.meanScore != null && item.meanScore > 0.0) {
                            LiquidGlassBadge(
                                text = String.format(Locale.US, "%.2f", item.meanScore),
                                color = Color(0xFFF59E0B),
                                icon = Icons.Rounded.Star
                            )
                        }
                        if (item.rank != null && item.rank > 0) {
                            LiquidGlassBadge(text = "#${item.rank}", color = cs.primary)
                        }
                        if (item.displayMediaType.isNotBlank()) {
                            LiquidGlassBadge(text = item.displayMediaType, color = cs.secondary)
                        }
                    }
                    val metaParts = buildList {
                        if (item.numEpisodes > 0) add("${item.numEpisodes} Ep") else add("Ep ?")
                        if (item.displayAiringStatus.isNotBlank()) add(item.displayAiringStatus)
                        if (item.seasonName != null && item.seasonYear != null) {
                            add("${MalEngine.seasonDisplayName(item.seasonName)} ${item.seasonYear}")
                        } else if (item.seasonYear != null) {
                            add("${item.seasonYear}")
                        }
                    }
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    if (item.studios.isNotEmpty()) {
                        Text(
                            text = "Studio: ${item.studios.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    if (!item.displayBroadcast.isNullOrBlank()) {
                        Text(
                            text = "Jadwal Tayang: ${item.displayBroadcast}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (item.genres.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(item.genres) { genre ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = cs.primary.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = genre,
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.primary,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            // Informasi Lengkap (Statistik & Detail)
            AnimeMoreInfoCard(item = item)

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

            // MyAnimeList Sync Section
            if (isLoggedIn) {
                Text(
                    text = "Simpan & Atur di MyAnimeList",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    MalWatchStatus.entries.forEach { statusOption ->
                        FilterChip(
                            selected = selectedStatus == statusOption,
                            onClick = {
                                selectedStatus = statusOption
                                if (statusOption == MalWatchStatus.COMPLETED && item.numEpisodes > 0) {
                                    watchedEps = item.numEpisodes
                                }
                            },
                            label = { Text(statusOption.label) },
                            modifier = Modifier.testTag("mal_status_chip_${statusOption.apiValue}")
                        )
                    }
                }

                // Episode stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Episode ditonton",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { watchedEps = (watchedEps - 1).coerceAtLeast(0) },
                            modifier = Modifier.testTag("mal_ep_dec_btn")
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Kurangi episode")
                        }
                        Text(
                            text = if (item.numEpisodes > 0) "$watchedEps / ${item.numEpisodes}" else "$watchedEps",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary
                        )
                        IconButton(
                            onClick = {
                                val next = watchedEps + 1
                                watchedEps = if (item.numEpisodes > 0) next.coerceAtMost(item.numEpisodes) else next
                            },
                            modifier = Modifier.testTag("mal_ep_inc_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah episode")
                        }
                    }
                }

                // Score selector
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (selectedScore == 0) "Skor: Belum dinilai" else "Skor: $selectedScore / 10",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurface
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items((0..10).toList()) { scoreVal ->
                            FilterChip(
                                selected = selectedScore == scoreVal,
                                onClick = { selectedScore = scoreVal },
                                label = { Text(if (scoreVal == 0) "-" else "$scoreVal") }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (item.myListStatus != null) {
                        OutlinedButton(
                            onClick = onDeleteStatus,
                            enabled = !isSaving,
                            modifier = Modifier.testTag("mal_delete_status_btn")
                        ) {
                            Icon(Icons.Rounded.BookmarkRemove, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Hapus")
                        }
                    }
                    Button(
                        onClick = { onSaveStatus(selectedStatus, selectedScore, watchedEps) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mal_save_status_btn")
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = cs.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(if (item.myListStatus != null) "Perbarui List" else "Tambahkan ke List")
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = cs.primary.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Login MyAnimeList untuk simpan ke list & atur progres episode.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                onDismiss()
                                onRequestLogin()
                            },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text("Login")
                        }
                    }
                }
            }

            if (!item.synopsis.isNullOrBlank()) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
                Text(
                    text = "Sinopsis",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface
                )
                Text(
                    text = item.synopsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant
                )
            }

            OutlinedButton(
                onClick = {
                    if (MalAuthManager.isAllowedExternalUrl(item.malUrl)) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.malUrl)))
                        }.onFailure {
                            Toast.makeText(context, "Tidak dapat membuka tautan MyAnimeList.", Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("mal_open_web_btn")
            ) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Buka di MyAnimeList")
            }
        }
    }
}

@Composable
private fun AnimeMoreInfoCard(item: MalAnimeItem) {
    val cs = MaterialTheme.colorScheme

    val statBoxes = buildList {
        val scoreVal = item.meanScore?.takeIf { it > 0.0 }
            ?.let { String.format(Locale.US, "%.2f", it) }
        if (scoreVal != null) {
            val sub = item.scoredBy?.takeIf { it > 0 }
                ?.let { "${MalAnimeItem.formatCount(it)} penilai" }
            add(Triple("Skor", scoreVal, sub))
        }
        item.rank?.takeIf { it > 0 }?.let {
            add(Triple("Rangking", "#${MalAnimeItem.formatCount(it)}", "Skor global MAL"))
        }
        item.popularity?.takeIf { it > 0 }?.let {
            add(Triple("Popularitas", "#${MalAnimeItem.formatCount(it)}", "Peringkat member"))
        }
        item.members?.takeIf { it > 0 }?.let {
            add(Triple("Member", MalAnimeItem.formatCount(it), "Pengguna MAL"))
        }
        item.favorites?.takeIf { it > 0 }?.let {
            add(Triple("Favorit", MalAnimeItem.formatCount(it), "Disimpan favorit"))
        }
        add(
            Triple(
                "Episode",
                if (item.numEpisodes > 0) "${item.numEpisodes} Ep" else "Belum Pasti",
                item.duration
            )
        )
    }

    val seasonLabel = when {
        item.seasonName != null && item.seasonYear != null ->
            "${MalEngine.seasonDisplayName(item.seasonName)} ${item.seasonYear}"
        item.seasonYear != null -> "${item.seasonYear}"
        else -> null
    }
    val broadcastRows = buildList {
        item.displayRating?.let { add("Rating Usia" to it) }
        item.displayMediaType.takeIf { it.isNotBlank() }?.let { add("Tipe" to it) }
        item.displayAiringStatus.takeIf { it.isNotBlank() }?.let { add("Status" to it) }
        seasonLabel?.let { add("Musim" to it) }
        item.displayBroadcast?.takeIf { it.isNotBlank() }?.let { add("Jadwal Tayang" to it) }
        item.airedString?.takeIf { it.isNotBlank() }?.let { add("Tanggal Tayang" to it) }
        item.duration?.takeIf { it.isNotBlank() }?.let { add("Durasi" to it) }
    }
    val productionRows = buildList {
        item.displaySource?.let { add("Sumber" to it) }
        if (item.studios.isNotEmpty()) add("Studio" to item.studios.joinToString(", "))
        if (item.producers.isNotEmpty()) add("Produser" to item.producers.joinToString(", "))
        if (item.licensors.isNotEmpty()) add("Licensor" to item.licensors.joinToString(", "))
    }
    val titleRows = buildList {
        item.alternativeTitleEn?.takeIf { !it.equals(item.title, ignoreCase = true) }?.let {
            add("Inggris" to it)
        }
        item.alternativeTitleJp?.let { add("Jepang" to it) }
    }

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mal_detail_more_info_card"),
        padding = 14.dp
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = "Informasi Lengkap",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = cs.onSurface
            )

            // Clean 2-column stat tiles (prevents truncation on large counts)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                statBoxes.chunked(2).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { (label, value, subtitle) ->
                            Surface(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                color = cs.surfaceContainerHigh.copy(alpha = 0.65f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = value,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (!subtitle.isNullOrBlank()) {
                                        Text(
                                            text = subtitle,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = cs.onSurfaceVariant.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                        if (rowItems.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (broadcastRows.isNotEmpty()) {
                AnimeInfoGroup(title = "Siaran & Rilis", rows = broadcastRows)
            }
            if (productionRows.isNotEmpty()) {
                AnimeInfoGroup(title = "Produksi", rows = productionRows)
            }
            if (titleRows.isNotEmpty()) {
                AnimeInfoGroup(title = "Judul Alternatif", rows = titleRows)
            }
        }
    }
}

@Composable
private fun AnimeInfoGroup(
    title: String,
    rows: List<Pair<String, String>>
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))
        Text(
            text = title.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = cs.primary,
            modifier = Modifier.padding(top = 2.dp)
        )
        rows.forEachIndexed { idx, (label, value) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.width(102.dp)
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurface,
                    modifier = Modifier.weight(1f)
                )
            }
            if (idx < rows.lastIndex) {
                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.16f))
            }
        }
    }
}
