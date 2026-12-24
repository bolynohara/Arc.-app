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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.OpenInNew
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
import com.example.core.anime.MalAuthManager
import com.example.core.anime.MalMangaItem
import com.example.core.anime.MalMangaReadStatus
import com.example.ui.theme.LiquidGlassBadge
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MangaDetailSheet(
    item: MalMangaItem,
    isLoggedIn: Boolean,
    isSaving: Boolean,
    onSaveStatus: (MalMangaReadStatus, Int, Int, Int) -> Unit,
    onDeleteStatus: () -> Unit,
    onRequestLogin: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedStatus by remember(item.id, item.myListStatus) {
        mutableStateOf(item.myListStatus?.status ?: MalMangaReadStatus.READING)
    }
    var selectedScore by remember(item.id, item.myListStatus) {
        mutableIntStateOf(item.myListStatus?.score ?: 0)
    }
    var readChapters by remember(item.id, item.myListStatus) {
        mutableIntStateOf(item.myListStatus?.numChaptersRead ?: 0)
    }
    var readVolumes by remember(item.id, item.myListStatus) {
        mutableIntStateOf(item.myListStatus?.numVolumesRead ?: 0)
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
                            contentDescription = "Sampul ${item.title}",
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
                        if (item.numChapters > 0) add("${item.numChapters} Ch") else add("Ch ?")
                        if (item.numVolumes > 0) add("${item.numVolumes} Vol")
                        if (item.displayPublishingStatus.isNotBlank()) add(item.displayPublishingStatus)
                    }
                    Text(
                        text = metaParts.joinToString(" • "),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    if (item.authors.isNotEmpty()) {
                        Text(
                            text = "Kreator: ${item.authors.joinToString(", ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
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

            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.35f))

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
                    MalMangaReadStatus.entries.forEach { statusOption ->
                        FilterChip(
                            selected = selectedStatus == statusOption,
                            onClick = {
                                selectedStatus = statusOption
                                if (statusOption == MalMangaReadStatus.COMPLETED) {
                                    if (item.numChapters > 0) readChapters = item.numChapters
                                    if (item.numVolumes > 0) readVolumes = item.numVolumes
                                }
                            },
                            label = { Text(statusOption.label) },
                            modifier = Modifier.testTag("mal_manga_status_chip_${statusOption.apiValue}")
                        )
                    }
                }

                // Chapter stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Chapter dibaca",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { readChapters = (readChapters - 1).coerceAtLeast(0) },
                            modifier = Modifier.testTag("mal_ch_dec_btn")
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Kurangi chapter")
                        }
                        Text(
                            text = if (item.numChapters > 0) "$readChapters / ${item.numChapters}" else "$readChapters",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary
                        )
                        IconButton(
                            onClick = {
                                val next = readChapters + 1
                                readChapters = if (item.numChapters > 0) next.coerceAtMost(item.numChapters) else next
                            },
                            modifier = Modifier.testTag("mal_ch_inc_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah chapter")
                        }
                    }
                }

                // Volume stepper
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Volume dibaca",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurface
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { readVolumes = (readVolumes - 1).coerceAtLeast(0) },
                            modifier = Modifier.testTag("mal_vol_dec_btn")
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "Kurangi volume")
                        }
                        Text(
                            text = if (item.numVolumes > 0) "$readVolumes / ${item.numVolumes}" else "$readVolumes",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.primary
                        )
                        IconButton(
                            onClick = {
                                val next = readVolumes + 1
                                readVolumes = if (item.numVolumes > 0) next.coerceAtMost(item.numVolumes) else next
                            },
                            modifier = Modifier.testTag("mal_vol_inc_btn")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah volume")
                        }
                    }
                }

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
                            modifier = Modifier.testTag("mal_manga_delete_btn")
                        ) {
                            Icon(Icons.Rounded.BookmarkRemove, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Hapus")
                        }
                    }
                    Button(
                        onClick = { onSaveStatus(selectedStatus, selectedScore, readChapters, readVolumes) },
                        enabled = !isSaving,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mal_manga_save_btn")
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
                            text = "Login MyAnimeList untuk simpan manga & atur progres chapter.",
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
                    .testTag("mal_manga_open_web_btn")
            ) {
                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Buka di MyAnimeList")
            }
        }
    }
}
