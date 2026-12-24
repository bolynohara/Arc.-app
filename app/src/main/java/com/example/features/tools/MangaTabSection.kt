package com.example.features.tools

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.anime.MalAuthManager
import com.example.core.anime.MalEngine
import com.example.core.anime.MalMangaItem
import com.example.core.anime.MalMangaRankingType
import com.example.core.anime.MalMangaReadStatus
import com.example.core.anime.MalSession
import com.example.core.anime.MalSessionStore
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.harmoniGlassControlBorder
import com.example.ui.theme.harmoniGlassControlFill
import com.example.ui.theme.harmoniSearchFieldColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MangaTabSection(
    session: MalSession,
    sessionStore: MalSessionStore,
    bottomPadding: Dp,
    onRequestLogin: () -> Unit,
    headerContent: (@Composable () -> Unit)? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    var modeIndex by remember { mutableIntStateOf(0) } // 0: Rangking, 1: Cari, 2: List Saya
    var rankingType by remember { mutableStateOf(MalMangaRankingType.ALL) }
    var listFilter by remember { mutableStateOf<MalMangaReadStatus?>(null) }

    val rankingCache = remember { mutableStateMapOf<MalMangaRankingType, List<MalMangaItem>>() }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<MalMangaItem>>(emptyList()) }
    var myMangaList by remember { mutableStateOf<List<MalMangaItem>>(emptyList()) }

    var isLoading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var selectedManga by remember { mutableStateOf<MalMangaItem?>(null) }

    suspend fun loadManga(forceRefresh: Boolean = false) {
        if (forceRefresh) isRefreshing = true else isLoading = true
        errorMsg = null
        val token = MalAuthManager.getValidAccessToken(sessionStore)
        try {
            when (modeIndex) {
                0 -> {
                    val cached = rankingCache[rankingType]
                    if (cached.isNullOrEmpty() || forceRefresh) {
                        MalEngine.fetchTopManga(rankingType = rankingType, accessToken = token)
                            .onSuccess { rankingCache[rankingType] = it }
                            .onFailure { errorMsg = it.message ?: "Gagal memuat rangking manga." }
                    }
                }
                1 -> {
                    if (searchQuery.isNotBlank()) {
                        MalEngine.searchManga(query = searchQuery, accessToken = token)
                            .onSuccess { searchResults = it }
                            .onFailure { errorMsg = it.message ?: "Pencarian manga gagal." }
                    }
                }
                2 -> {
                    if (token != null) {
                        MalEngine.fetchMyMangaList(token, statusFilter = listFilter)
                            .onSuccess { myMangaList = it }
                            .onFailure { errorMsg = it.message ?: "Gagal memuat daftar manga Anda." }
                    }
                }
            }
        } finally {
            isLoading = false
            isRefreshing = false
        }
    }

    fun applyLocalUpdate(mangaId: Int, updatedItem: MalMangaItem?) {
        rankingCache.keys.toList().forEach { key ->
            rankingCache[key] = rankingCache[key].orEmpty().map { existing ->
                if (existing.id == mangaId) existing.copy(myListStatus = updatedItem?.myListStatus) else existing
            }
        }
        searchResults = searchResults.map { existing ->
            if (existing.id == mangaId) existing.copy(myListStatus = updatedItem?.myListStatus) else existing
        }
        myMangaList = if (updatedItem?.myListStatus == null) {
            myMangaList.filterNot { it.id == mangaId }
        } else {
            val found = myMangaList.any { it.id == mangaId }
            val updated = if (found) {
                myMangaList.map { if (it.id == mangaId) it.copy(myListStatus = updatedItem.myListStatus) else it }
            } else {
                listOf(updatedItem) + myMangaList
            }
            if (listFilter != null) updated.filter { it.myListStatus?.status == listFilter } else updated
        }
        if (selectedManga?.id == mangaId) {
            selectedManga = selectedManga?.copy(myListStatus = updatedItem?.myListStatus)
        }
    }

    LaunchedEffect(modeIndex, rankingType, listFilter, session.isLoggedIn) {
        if (modeIndex != 1) {
            loadManga(forceRefresh = modeIndex == 2)
        }
    }

    selectedManga?.let { item ->
        MangaDetailSheet(
            item = item,
            isLoggedIn = session.isLoggedIn,
            isSaving = isSaving,
            onSaveStatus = { status, score, chapters, volumes ->
                scope.launch {
                    val token = MalAuthManager.getValidAccessToken(sessionStore)
                    if (token == null) {
                        Toast.makeText(context, "Sesi login berakhir, silakan login ulang.", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    isSaving = true
                    MalEngine.updateMyMangaListStatus(token, item.id, status, score, chapters, volumes)
                        .onSuccess { updated ->
                            applyLocalUpdate(item.id, item.copy(myListStatus = updated))
                            Toast.makeText(context, "${item.title} diperbarui di MyAnimeList", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            Toast.makeText(context, it.message ?: "Gagal menyimpan perubahan.", Toast.LENGTH_SHORT).show()
                        }
                    isSaving = false
                }
            },
            onDeleteStatus = {
                scope.launch {
                    val token = MalAuthManager.getValidAccessToken(sessionStore) ?: return@launch
                    isSaving = true
                    MalEngine.deleteMyMangaListStatus(token, item.id)
                        .onSuccess {
                            applyLocalUpdate(item.id, null)
                            selectedManga = null
                            Toast.makeText(context, "${item.title} dihapus dari list", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            Toast.makeText(context, it.message ?: "Gagal menghapus manga.", Toast.LENGTH_SHORT).show()
                        }
                    isSaving = false
                }
            },
            onRequestLogin = onRequestLogin,
            onDismiss = { selectedManga = null }
        )
    }

    val currentList = when (modeIndex) {
        0 -> rankingCache[rankingType].orEmpty()
        1 -> searchResults
        else -> myMangaList
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { scope.launch { loadManga(forceRefresh = true) } },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (headerContent != null) {
                item(key = "manga_shared_header") {
                    headerContent()
                }
            }
            item(key = "manga_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val modes = listOf("Rangking", "Cari Manga", "List Saya")
                        itemsIndexed(modes) { idx, label ->
                            FilterChip(
                                selected = modeIndex == idx,
                                onClick = { modeIndex = idx },
                                label = { Text(label) },
                                modifier = Modifier.testTag("mal_manga_mode_$idx")
                            )
                        }
                    }

                    if (modeIndex == 0) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(MalMangaRankingType.entries) { type ->
                                FilterChip(
                                    selected = rankingType == type,
                                    onClick = { rankingType = type },
                                    label = { Text(type.label) },
                                    modifier = Modifier.testTag("mal_manga_rank_type_${type.apiValue}")
                                )
                            }
                        }
                    } else if (modeIndex == 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Cari manga / manhwa / novel...") },
                                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = {
                                            searchQuery = ""
                                            searchResults = emptyList()
                                        }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(18.dp),
                                colors = harmoniSearchFieldColors(),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = {
                                    focusManager.clearFocus()
                                    if (searchQuery.isNotBlank()) {
                                        scope.launch { loadManga(forceRefresh = true) }
                                    } else {
                                        Toast.makeText(context, "Masukkan judul manga terlebih dahulu.", Toast.LENGTH_SHORT).show()
                                    }
                                }),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mal_manga_search_input")
                            )
                            Surface(
                                onClick = {
                                    focusManager.clearFocus()
                                    if (searchQuery.isNotBlank()) {
                                        scope.launch { loadManga(forceRefresh = true) }
                                    } else {
                                        Toast.makeText(context, "Masukkan judul manga terlebih dahulu.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = !isLoading && !isRefreshing,
                                shape = RoundedCornerShape(18.dp),
                                color = harmoniGlassControlFill(selected = searchQuery.isNotBlank()),
                                border = BorderStroke(1.dp, harmoniGlassControlBorder(selected = searchQuery.isNotBlank())),
                                modifier = Modifier
                                    .size(56.dp)
                                    .testTag("mal_manga_search_submit_btn")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = "Cari manga",
                                        tint = if (searchQuery.isNotBlank()) cs.primary else cs.onSurface
                                    )
                                }
                            }
                        }
                    } else if (session.isLoggedIn) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            item {
                                FilterChip(
                                    selected = listFilter == null,
                                    onClick = { listFilter = null },
                                    label = { Text("Semua") }
                                )
                            }
                            items(MalMangaReadStatus.entries) { st ->
                                FilterChip(
                                    selected = listFilter == st,
                                    onClick = { listFilter = st },
                                    label = { Text(st.label) }
                                )
                            }
                        }
                    }
                }
            }
            if (modeIndex == 2 && !session.isLoggedIn) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.AutoStories,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = "Masuk untuk melihat List Manga Anda",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface
                                )
                                Text(
                                    text = "Hubungkan akun MyAnimeList agar daftar bacaan manga, skor, dan progres chapter tersinkronisasi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                                Button(onClick = onRequestLogin) {
                                    Icon(Icons.AutoMirrored.Rounded.Login, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Login MyAnimeList")
                                }
                            }
                        }
                    }
                } else if (isLoading && currentList.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                } else if (errorMsg != null && currentList.isEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 16.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = errorMsg ?: "Terjadi kesalahan",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.error
                                )
                                OutlinedButton(onClick = { scope.launch { loadManga(forceRefresh = true) } }) {
                                    Text("Coba Lagi")
                                }
                            }
                        }
                    }
                } else if (currentList.isEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
                            Text(
                                text = when (modeIndex) {
                                    1 -> "Ketik judul manga lalu tekan Cari di keyboard."
                                    2 -> "Belum ada manga di kategori ini."
                                    else -> "Data manga belum tersedia."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val title = when (modeIndex) {
                                0 -> "Rangking Manga • ${rankingType.label}"
                                1 -> "Hasil Pencarian (${currentList.size})"
                                else -> "List Manga Saya (${currentList.size})"
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }

                    itemsIndexed(currentList, key = { _, it -> "manga_${modeIndex}_${rankingType.apiValue}_${it.id}" }) { index, manga ->
                        MangaItemCard(
                            manga = manga,
                            showQuickIncrement = session.isLoggedIn && manga.myListStatus != null,
                            rankingPosition = if (modeIndex == 0) index + 1 else null,
                            onClick = {
                                selectedManga = manga
                                scope.launch {
                                    val token = MalAuthManager.getValidAccessToken(sessionStore)
                                    MalEngine.fetchMangaDetail(manga.id, token).onSuccess { detail ->
                                        if (selectedManga?.id == manga.id) {
                                            selectedManga = detail.copy(
                                                myListStatus = detail.myListStatus ?: manga.myListStatus
                                            )
                                        }
                                    }
                                }
                            },
                            onQuickIncrementCh = {
                                val st = manga.myListStatus ?: return@MangaItemCard
                                val nextCh = (st.numChaptersRead + 1).let {
                                    if (manga.numChapters > 0) it.coerceAtMost(manga.numChapters) else it
                                }
                                val nextStatus = if (manga.numChapters > 0 && nextCh >= manga.numChapters) {
                                    MalMangaReadStatus.COMPLETED
                                } else st.status
                                scope.launch {
                                    val token = MalAuthManager.getValidAccessToken(sessionStore) ?: return@launch
                                    MalEngine.updateMyMangaListStatus(
                                        token,
                                        manga.id,
                                        nextStatus,
                                        st.score,
                                        nextCh,
                                        st.numVolumesRead
                                    ).onSuccess { updated ->
                                        applyLocalUpdate(manga.id, manga.copy(myListStatus = updated))
                                    }.onFailure {
                                        Toast.makeText(context, it.message ?: "Gagal memperbarui chapter.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            }
                        )
                }
            }
        }
    }
}
