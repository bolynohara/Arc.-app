package com.example.features.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.core.anime.MalAnimeItem
import com.example.core.anime.MalAnimeRankingType
import com.example.core.anime.MalAuthManager
import com.example.core.anime.MalDataSource
import com.example.core.anime.MalEngine
import com.example.core.anime.MalScheduleDay
import com.example.core.anime.MalSession
import com.example.core.anime.MalSessionStore
import com.example.core.anime.MalWatchStatus
import com.example.ui.theme.LiquidGlassBadge
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassSegmentedTabs
import com.example.ui.theme.harmoniSearchFieldColors
import kotlinx.coroutines.launch

private const val TAB_RANKING = 0
private const val TAB_CURRENT_SEASON = 1
private const val TAB_UPCOMING = 2
private const val TAB_SCHEDULE = 3
private const val TAB_MANGA = 4
private const val TAB_MY_LIST = 5

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimeListTab(bottomPadding: Dp) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val sessionStore = remember { MalSessionStore(context.applicationContext) }
    val session by sessionStore.sessionFlow.collectAsStateWithLifecycle(initialValue = MalSession())
    val authMessage by MalAuthManager.authMessage.collectAsStateWithLifecycle()
    val isExchanging by MalAuthManager.isExchanging.collectAsStateWithLifecycle()
    val authCompletedTick by MalAuthManager.authCompletedTick.collectAsStateWithLifecycle()

    val innerTabs = remember {
        listOf("Rangking", "Musim Baru", "Akan Datang", "Jadwal", "Manga", "List Saya")
    }
    var activeTab by remember { mutableIntStateOf(TAB_RANKING) }
    var isSearchMode by remember { mutableStateOf(false) }
    var rankingType by remember { mutableStateOf(MalAnimeRankingType.ALL) }
    val todayDay = remember { MalScheduleDay.today() }
    var selectedDay by remember { mutableStateOf(todayDay) }
    var listFilter by remember { mutableStateOf<MalWatchStatus?>(null) }

    val rankingCache = remember { mutableStateMapOf<MalAnimeRankingType, List<MalAnimeItem>>() }
    var seasonalAnime by remember { mutableStateOf<List<MalAnimeItem>>(emptyList()) }
    var upcomingAnime by remember { mutableStateOf<List<MalAnimeItem>>(emptyList()) }
    val scheduleCache = remember { mutableStateMapOf<MalScheduleDay, List<MalAnimeItem>>() }
    var searchResults by remember { mutableStateOf<List<MalAnimeItem>>(emptyList()) }
    var myAnimeList by remember { mutableStateOf<List<MalAnimeItem>>(emptyList()) }
    var searchQuery by remember { mutableStateOf("") }

    var isLoading by remember { mutableStateOf(false) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isSavingStatus by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var selectedAnime by remember { mutableStateOf<MalAnimeItem?>(null) }
    var showSetupDialog by remember { mutableStateOf(false) }
    var showLogoutDialog by remember { mutableStateOf(false) }

    fun triggerLogin() {
        if (!MalAuthManager.isClientIdConfigured()) {
            showSetupDialog = true
            return
        }
        scope.launch {
            MalAuthManager.startLogin(context, sessionStore).onFailure { err ->
                Toast.makeText(
                    context,
                    err.message ?: "Gagal membuka halaman login MyAnimeList.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    suspend fun loadActiveTab(forceRefresh: Boolean = false) {
        if (!isSearchMode && activeTab == TAB_MANGA) return
        if (forceRefresh) isRefreshing = true else isLoading = true
        errorMsg = null
        val token = MalAuthManager.getValidAccessToken(sessionStore)
        try {
            if (isSearchMode) {
                if (searchQuery.isNotBlank()) {
                    MalEngine.searchAnime(query = searchQuery, accessToken = token)
                        .onSuccess { searchResults = it }
                        .onFailure { errorMsg = it.message ?: "Pencarian anime gagal." }
                }
            } else when (activeTab) {
                TAB_RANKING -> {
                    if (rankingCache[rankingType].isNullOrEmpty() || forceRefresh) {
                        MalEngine.fetchTopAnime(accessToken = token, rankingType = rankingType)
                            .onSuccess { rankingCache[rankingType] = it }
                            .onFailure { errorMsg = it.message ?: "Gagal memuat rangking anime." }
                    }
                }
                TAB_CURRENT_SEASON -> {
                    if (seasonalAnime.isEmpty() || forceRefresh) {
                        MalEngine.fetchSeasonalAnime(accessToken = token)
                            .onSuccess { seasonalAnime = it }
                            .onFailure { errorMsg = it.message ?: "Gagal memuat anime musim terbaru." }
                    }
                }
                TAB_UPCOMING -> {
                    if (upcomingAnime.isEmpty() || forceRefresh) {
                        MalEngine.fetchUpcomingAnime(accessToken = token)
                            .onSuccess { upcomingAnime = it }
                            .onFailure { errorMsg = it.message ?: "Gagal memuat anime musim akan datang." }
                    }
                }
                TAB_SCHEDULE -> {
                    if (scheduleCache[selectedDay].isNullOrEmpty() || forceRefresh) {
                        MalEngine.fetchWeeklySchedule(
                            day = selectedDay,
                            accessToken = token,
                            forceRefresh = forceRefresh
                        )
                            .onSuccess { scheduleCache[selectedDay] = it }
                            .onFailure { errorMsg = it.message ?: "Gagal memuat jadwal mingguan." }
                    }
                }
                TAB_MY_LIST -> {
                    if (token != null) {
                        MalEngine.fetchMyProfile(token).onSuccess { p ->
                            sessionStore.saveProfile(p.userId, p.username, p.avatarUrl, p.stats)
                        }
                        MalEngine.fetchMyAnimeList(token, statusFilter = listFilter)
                            .onSuccess { myAnimeList = it }
                            .onFailure { errorMsg = it.message ?: "Gagal memuat list anime akun Anda." }
                    }
                }
            }
        } finally {
            isLoading = false
            isRefreshing = false
        }
    }

    fun submitSearch() {
        focusManager.clearFocus()
        if (searchQuery.isNotBlank()) {
            isSearchMode = true
            scope.launch { loadActiveTab(forceRefresh = true) }
        } else {
            Toast.makeText(context, "Masukkan judul anime terlebih dahulu.", Toast.LENGTH_SHORT).show()
        }
    }

    fun applyLocalListUpdate(animeId: Int, newItem: MalAnimeItem?) {
        fun replace(list: List<MalAnimeItem>): List<MalAnimeItem> = list.map { existing ->
            if (existing.id == animeId) existing.copy(myListStatus = newItem?.myListStatus) else existing
        }
        rankingCache.keys.toList().forEach { key ->
            rankingCache[key] = replace(rankingCache[key].orEmpty())
        }
        scheduleCache.keys.toList().forEach { key ->
            scheduleCache[key] = replace(scheduleCache[key].orEmpty())
        }
        seasonalAnime = replace(seasonalAnime)
        upcomingAnime = replace(upcomingAnime)
        searchResults = replace(searchResults)
        myAnimeList = if (newItem?.myListStatus == null) {
            myAnimeList.filterNot { it.id == animeId }
        } else {
            val found = myAnimeList.any { it.id == animeId }
            val updated = if (found) replace(myAnimeList) else listOf(newItem) + myAnimeList
            if (listFilter != null) updated.filter { it.myListStatus?.status == listFilter } else updated
        }
        if (selectedAnime?.id == animeId) {
            selectedAnime = selectedAnime?.copy(myListStatus = newItem?.myListStatus)
        }
    }

    LaunchedEffect(authMessage) {
        if (!authMessage.isNullOrBlank()) {
            Toast.makeText(context, authMessage, Toast.LENGTH_LONG).show()
            MalAuthManager.clearAuthMessage()
        }
    }

    LaunchedEffect(authCompletedTick) {
        if (authCompletedTick > 0) {
            activeTab = TAB_MY_LIST
            loadActiveTab(forceRefresh = true)
        }
    }

    LaunchedEffect(activeTab, rankingType, selectedDay, listFilter, session.isLoggedIn, isSearchMode) {
        if (!isSearchMode && activeTab != TAB_MANGA) {
            loadActiveTab(forceRefresh = activeTab == TAB_MY_LIST)
        }
    }

    if (showSetupDialog) {
        AlertDialog(
            onDismissRequest = { showSetupDialog = false },
            icon = { Icon(Icons.Rounded.Info, contentDescription = null, tint = cs.primary) },
            title = { Text("Konfigurasi Login MyAnimeList") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Jelajahi Rangking, Musim Baru, Akan Datang, Jadwal Mingguan, Manga, dan Pencarian sudah langsung aktif memakai data publik MyAnimeList.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant
                    )
                    Text(
                        text = "Untuk mengaktifkan login akun & sinkronisasi List Saya, tambahkan MAL_CLIENT_ID di panel Secrets AI Studio dari aplikasi OAuth2 Anda di myanimelist.net/apiconfig (tipe: Other).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cs.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = MalAuthManager.REDIRECT_URI,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.primary,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cb.setPrimaryClip(ClipData.newPlainText("MAL Redirect URI", MalAuthManager.REDIRECT_URI))
                                    Toast.makeText(context, "Redirect URI disalin", Toast.LENGTH_SHORT).show()
                                }
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Salin redirect URI", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showSetupDialog = false }) { Text("Mengerti") }
            }
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Keluar dari MyAnimeList?") },
            text = { Text("Sesi akun ${session.username.ifBlank { "MyAnimeList" }} akan dihapus dari perangkat ini.") },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        scope.launch {
                            MalAuthManager.logout(sessionStore)
                            myAnimeList = emptyList()
                        }
                    }
                ) { Text("Keluar") }
            },
            dismissButton = {
                TextButton(onClick = { showLogoutDialog = false }) { Text("Batal") }
            }
        )
    }

    selectedAnime?.let { item ->
        AnimeDetailSheet(
            item = item,
            isLoggedIn = session.isLoggedIn,
            isSaving = isSavingStatus,
            onSaveStatus = { status, score, watched ->
                scope.launch {
                    val token = MalAuthManager.getValidAccessToken(sessionStore)
                    if (token == null) {
                        Toast.makeText(context, "Sesi login berakhir, silakan login ulang.", Toast.LENGTH_SHORT).show()
                        return@launch
                    }
                    isSavingStatus = true
                    MalEngine.updateMyListStatus(token, item.id, status, score, watched)
                        .onSuccess { updated ->
                            applyLocalListUpdate(item.id, item.copy(myListStatus = updated))
                            Toast.makeText(context, "${item.title} diperbarui di MyAnimeList", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            Toast.makeText(context, it.message ?: "Gagal menyimpan perubahan.", Toast.LENGTH_SHORT).show()
                        }
                    isSavingStatus = false
                }
            },
            onDeleteStatus = {
                scope.launch {
                    val token = MalAuthManager.getValidAccessToken(sessionStore) ?: return@launch
                    isSavingStatus = true
                    MalEngine.deleteMyListStatus(token, item.id)
                        .onSuccess {
                            applyLocalListUpdate(item.id, null)
                            selectedAnime = null
                            Toast.makeText(context, "${item.title} dihapus dari list", Toast.LENGTH_SHORT).show()
                        }
                        .onFailure {
                            Toast.makeText(context, it.message ?: "Gagal menghapus anime.", Toast.LENGTH_SHORT).show()
                        }
                    isSavingStatus = false
                }
            },
            onRequestLogin = { triggerLogin() },
            onDismiss = { selectedAnime = null }
        )
    }

    val currentList = if (isSearchMode) {
        searchResults
    } else when (activeTab) {
        TAB_RANKING -> rankingCache[rankingType].orEmpty()
        TAB_CURRENT_SEASON -> seasonalAnime
        TAB_UPCOMING -> upcomingAnime
        TAB_SCHEDULE -> scheduleCache[selectedDay].orEmpty()
        TAB_MY_LIST -> myAnimeList
        else -> emptyList()
    }
    val dataSource = currentList.firstOrNull()?.source
        ?: if (activeTab == TAB_SCHEDULE) MalDataSource.JIKAN
        else if (session.isLoggedIn || MalAuthManager.isClientIdConfigured()) MalDataSource.MAL_API
        else MalDataSource.JIKAN

    Column(modifier = Modifier.fillMaxSize()) {
        // Account Header Card
        LiquidGlassCard(
            modifier = Modifier.fillMaxWidth(),
            padding = 14.dp
        ) {
            if (session.isLoggedIn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(cs.primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (session.avatarUrl.isNotBlank()) {
                            AsyncImage(
                                model = session.avatarUrl,
                                contentDescription = "Avatar ${session.username}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.matchParentSize()
                            )
                        } else {
                            Icon(Icons.Rounded.LiveTv, contentDescription = null, tint = cs.primary)
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.username.ifBlank { "Akun MyAnimeList" },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${session.stats.numWatching} nonton • ${session.stats.numCompleted} selesai • ${session.stats.numPlanToWatch} rencana",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    IconButton(
                        onClick = { showLogoutDialog = true },
                        modifier = Modifier.testTag("mal_logout_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Logout,
                            contentDescription = "Keluar dari MyAnimeList",
                            tint = cs.error
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFF2E51A2).copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.LiveTv,
                            contentDescription = "MyAnimeList",
                            tint = Color(0xFF2E51A2),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "MyAnimeList Engine",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                        Text(
                            text = if (isExchanging) "Menyelesaikan login..." else "Anime, jadwal mingguan, manga & rangking",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = { triggerLogin() },
                        enabled = !isExchanging,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("mal_login_btn")
                    ) {
                        if (isExchanging) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = cs.onPrimary
                            )
                        } else {
                            Icon(
                                Icons.AutoMirrored.Rounded.Login,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(Modifier.width(4.dp))
                        Text("Login", maxLines = 1)
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Search bar positioned above Rangking / Musim Baru tabs
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = {
                    searchQuery = it
                    if (it.isBlank() && isSearchMode) {
                        isSearchMode = false
                        searchResults = emptyList()
                    }
                },
                placeholder = { Text("Cari judul anime...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty() || isSearchMode) {
                        IconButton(onClick = {
                            searchQuery = ""
                            searchResults = emptyList()
                            isSearchMode = false
                            errorMsg = null
                        }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = harmoniSearchFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                modifier = Modifier
                    .weight(1f)
                    .testTag("mal_search_input")
            )
            Button(
                onClick = { submitSearch() },
                enabled = !isLoading && !isRefreshing,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 52.dp)
                    .testTag("mal_search_submit_btn")
            ) {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = "Cari anime",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text("Cari", maxLines = 1)
            }
        }

        Spacer(Modifier.height(10.dp))

        LiquidGlassSegmentedTabs(
            tabs = innerTabs,
            selectedIndex = if (isSearchMode) -1 else activeTab,
            onSelect = { idx ->
                isSearchMode = false
                errorMsg = null
                activeTab = idx
            },
            tagPrefix = "mal_subtab"
        )

        Spacer(Modifier.height(8.dp))

        if (!isSearchMode && activeTab == TAB_MANGA) {
            MangaTabSection(
                session = session,
                sessionStore = sessionStore,
                bottomPadding = bottomPadding,
                onRequestLogin = { triggerLogin() }
            )
            return@Column
        }

        if (!isSearchMode && activeTab == TAB_RANKING) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(MalAnimeRankingType.entries) { type ->
                    FilterChip(
                        selected = rankingType == type,
                        onClick = { rankingType = type },
                        label = { Text(type.label) },
                        modifier = Modifier.testTag("mal_rank_type_${type.apiValue}")
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        if (!isSearchMode && activeTab == TAB_SCHEDULE) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                items(MalScheduleDay.entries) { day ->
                    val label = if (day == todayDay) "${day.label} (Hari Ini)" else day.label
                    FilterChip(
                        selected = selectedDay == day,
                        onClick = { selectedDay = day },
                        label = { Text(label) },
                        modifier = Modifier.testTag("mal_schedule_day_${day.apiValue}")
                    )
                }
            }
            Text(
                text = "Kalender MyAnimeList (JST) • waktu tayang otomatis dikonversi ke WIB",
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )
            Spacer(Modifier.height(4.dp))
        }

        if (!isSearchMode && activeTab == TAB_MY_LIST && session.isLoggedIn) {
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
                items(MalWatchStatus.entries) { st ->
                    FilterChip(
                        selected = listFilter == st,
                        onClick = { listFilter = st },
                        label = { Text(st.label) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
        }

        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { scope.launch { loadActiveTab(forceRefresh = true) } },
            modifier = Modifier.weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!isSearchMode && activeTab == TAB_MY_LIST && !session.isLoggedIn) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.LiveTv,
                                    contentDescription = null,
                                    tint = cs.primary,
                                    modifier = Modifier.size(38.dp)
                                )
                                Text(
                                    text = "Masuk untuk melihat List Anime Anda",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface
                                )
                                Text(
                                    text = "Hubungkan akun MyAnimeList agar daftar tontonan, skor, dan progres episode tersinkronisasi.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                                Button(onClick = { triggerLogin() }) {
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
                                OutlinedButton(onClick = { scope.launch { loadActiveTab(forceRefresh = true) } }) {
                                    Text("Coba Lagi")
                                }
                            }
                        }
                    }
                } else if (currentList.isEmpty()) {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 20.dp) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = when {
                                        isSearchMode -> "Tidak ditemukan hasil untuk \"$searchQuery\"."
                                        activeTab == TAB_MY_LIST -> "Belum ada anime di kategori ini."
                                        activeTab == TAB_SCHEDULE -> "Belum ada jadwal tayang cocok dengan kalender MyAnimeList untuk hari ${selectedDay.label}."
                                        else -> "Data anime belum tersedia."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = cs.onSurfaceVariant
                                )
                                if (!isSearchMode && activeTab == TAB_SCHEDULE) {
                                    OutlinedButton(onClick = { scope.launch { loadActiveTab(forceRefresh = true) } }) {
                                        Text("Muat Ulang Jadwal")
                                    }
                                }
                            }
                        }
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val title = if (isSearchMode) {
                                "Hasil Pencarian (${currentList.size})"
                            } else when (activeTab) {
                                TAB_RANKING -> "Rangking Anime • ${rankingType.label}"
                                TAB_CURRENT_SEASON -> {
                                    val (y, s) = MalEngine.currentSeason()
                                    "${MalEngine.seasonDisplayName(s)} $y"
                                }
                                TAB_UPCOMING -> {
                                    val (y, s) = MalEngine.nextSeason()
                                    "Akan Datang • ${MalEngine.seasonDisplayName(s)} $y"
                                }
                                TAB_SCHEDULE -> "Jadwal ${selectedDay.label} (${currentList.size})"
                                else -> "List Saya (${currentList.size})"
                            }
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(8.dp))
                            LiquidGlassBadge(text = dataSource.label, color = cs.primary)
                        }
                    }

                    itemsIndexed(
                        items = currentList,
                        key = { _, it -> "${if (isSearchMode) "search" else activeTab}_${rankingType.apiValue}_${selectedDay.apiValue}_${it.id}" }
                    ) { index, anime ->
                        AnimeItemCard(
                            anime = anime,
                            showQuickIncrement = session.isLoggedIn && anime.myListStatus != null,
                            rankingPosition = if (!isSearchMode && activeTab == TAB_RANKING) index + 1 else null,
                            showBroadcast = !isSearchMode && activeTab == TAB_SCHEDULE,
                            onClick = {
                                selectedAnime = anime
                                scope.launch {
                                    val token = MalAuthManager.getValidAccessToken(sessionStore)
                                    MalEngine.fetchAnimeDetail(anime.id, token).onSuccess { detail ->
                                        if (selectedAnime?.id == anime.id) {
                                            selectedAnime = detail.copy(
                                                myListStatus = detail.myListStatus ?: anime.myListStatus
                                            )
                                        }
                                    }
                                }
                            },
                            onQuickIncrementEp = {
                                val st = anime.myListStatus ?: return@AnimeItemCard
                                val nextEp = (st.numEpisodesWatched + 1).let {
                                    if (anime.numEpisodes > 0) it.coerceAtMost(anime.numEpisodes) else it
                                }
                                val nextStatus = if (anime.numEpisodes > 0 && nextEp >= anime.numEpisodes) {
                                    MalWatchStatus.COMPLETED
                                } else st.status
                                scope.launch {
                                    val token = MalAuthManager.getValidAccessToken(sessionStore) ?: return@launch
                                    MalEngine.updateMyListStatus(token, anime.id, nextStatus, st.score, nextEp)
                                        .onSuccess { updated ->
                                            applyLocalListUpdate(anime.id, anime.copy(myListStatus = updated))
                                        }
                                        .onFailure {
                                            Toast.makeText(context, it.message ?: "Gagal memperbarui episode.", Toast.LENGTH_SHORT).show()
                                        }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
