package com.example.features.tools

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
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
import com.example.core.anime.MalAuthConfigException
import com.example.core.anime.MalAuthManager
import com.example.core.anime.MalEngine
import com.example.core.anime.MalScheduleDay
import com.example.core.anime.MalSession
import com.example.core.anime.MalSessionStore
import com.example.core.anime.MalWatchStatus
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LiquidGlassSegmentedTabs
import com.example.ui.theme.harmoniGlassControlBorder
import com.example.ui.theme.harmoniGlassControlFill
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
    val savedCustomClientId by sessionStore.customClientIdFlow.collectAsStateWithLifecycle(initialValue = "")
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
    var isCheckingLogin by remember { mutableStateOf(false) }
    var setupErrorMsg by remember { mutableStateOf<String?>(null) }

    fun triggerLogin() {
        if (isCheckingLogin || isExchanging) return
        scope.launch {
            val clientId = MalAuthManager.resolveClientId(sessionStore)
            if (clientId == null) {
                setupErrorMsg = null
                showSetupDialog = true
                return@launch
            }
            isCheckingLogin = true
            try {
                MalAuthManager.startLogin(context, sessionStore).onFailure { err ->
                    if (err is MalAuthConfigException) {
                        setupErrorMsg = err.message
                        showSetupDialog = true
                    } else {
                        Toast.makeText(
                            context,
                            err.message ?: "Gagal membuka halaman login MyAnimeList.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } finally {
                isCheckingLogin = false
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
        var clientIdInput by remember(savedCustomClientId) { mutableStateOf(savedCustomClientId) }
        AlertDialog(
            onDismissRequest = {
                if (!isCheckingLogin) {
                    showSetupDialog = false
                    setupErrorMsg = null
                }
            },
            icon = { Icon(Icons.Rounded.Info, contentDescription = null, tint = cs.primary) },
            title = { Text("Login MyAnimeList") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    setupErrorMsg?.takeIf { it.isNotBlank() }?.let { errText ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = cs.errorContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errText,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onErrorContainer,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                    Text(
                        text = "Di myanimelist.net/apiconfig, buat app bertipe 'Other' lalu isi App Redirect URL persis di bawah ini. Tempel Client ID (bukan Client Secret).",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = clientIdInput,
                        onValueChange = {
                            clientIdInput = it
                            if (setupErrorMsg != null) setupErrorMsg = null
                        },
                        label = { Text("MAL Client ID") },
                        placeholder = { Text("Tempel Client ID dari apiconfig") },
                        singleLine = true,
                        enabled = !isCheckingLogin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("mal_client_id_input")
                    )
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = cs.surfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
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
                    OutlinedButton(
                        onClick = {
                            MalAuthManager.openApiConfig(context).onFailure {
                                Toast.makeText(context, "Tidak dapat membuka myanimelist.net/apiconfig.", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = !isCheckingLogin,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("mal_open_auth_dialog_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Buka apiconfig MAL")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isCheckingLogin,
                    onClick = {
                        val cleaned = clientIdInput.trim()
                        scope.launch {
                            val hasFallbackId = MalAuthManager.configuredClientId() != null
                            if (cleaned.isEmpty() && !hasFallbackId) {
                                setupErrorMsg = "Masukkan Client ID dari myanimelist.net/apiconfig terlebih dahulu."
                                return@launch
                            }
                            if (cleaned.isNotEmpty()) {
                                sessionStore.saveCustomClientId(cleaned)
                            }
                            setupErrorMsg = null
                            isCheckingLogin = true
                            try {
                                MalAuthManager.startLogin(context, sessionStore)
                                    .onSuccess {
                                        showSetupDialog = false
                                    }
                                    .onFailure { err ->
                                        setupErrorMsg = err.message ?: "Gagal memvalidasi login MyAnimeList."
                                    }
                            } finally {
                                isCheckingLogin = false
                            }
                        }
                    },
                    modifier = Modifier.testTag("mal_save_client_id_login_btn")
                ) {
                    if (isCheckingLogin) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = cs.onPrimary
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Memeriksa...")
                    } else {
                        Text("Simpan & Login")
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isCheckingLogin,
                    onClick = {
                        showSetupDialog = false
                        setupErrorMsg = null
                    }
                ) { Text("Batal") }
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
    val topHeaderContent: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                text = when {
                                    isExchanging -> "Menyelesaikan login..."
                                    isCheckingLogin -> "Memeriksa otorisasi MAL..."
                                    else -> "Anime, jadwal mingguan, manga & rangking"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = {
                                setupErrorMsg = null
                                showSetupDialog = true
                            },
                            enabled = !isExchanging && !isCheckingLogin,
                            modifier = Modifier.testTag("mal_setup_btn")
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = "Atur Client ID MyAnimeList",
                                tint = cs.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Button(
                            onClick = { triggerLogin() },
                            enabled = !isExchanging && !isCheckingLogin,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("mal_login_btn")
                        ) {
                            if (isExchanging || isCheckingLogin) {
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

            // Search bar styled like Doa search (rounded field + 56dp glass search button)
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
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Hapus pencarian",
                                    tint = cs.onSurface
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = harmoniSearchFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submitSearch() }),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("mal_search_input")
                )
                Surface(
                    onClick = { submitSearch() },
                    enabled = !isLoading && !isRefreshing,
                    shape = RoundedCornerShape(18.dp),
                    color = harmoniGlassControlFill(selected = isSearchMode),
                    border = BorderStroke(1.dp, harmoniGlassControlBorder(selected = isSearchMode)),
                    modifier = Modifier
                        .size(56.dp)
                        .testTag("mal_search_submit_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Cari anime",
                            tint = if (isSearchMode || searchQuery.isNotBlank()) cs.primary else cs.onSurface
                        )
                    }
                }
            }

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
        }
    }

    if (!isSearchMode && activeTab == TAB_MANGA) {
        MangaTabSection(
            session = session,
            sessionStore = sessionStore,
            bottomPadding = bottomPadding,
            onRequestLogin = { triggerLogin() },
            headerContent = topHeaderContent
        )
        return
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { scope.launch { loadActiveTab(forceRefresh = true) } },
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Scrollable header, search bar & tabs so they naturally scroll away when scrolling down
            item(key = "anime_top_header") {
                topHeaderContent()
            }

            if (!isSearchMode && activeTab == TAB_RANKING) {
                item(key = "anime_ranking_filters") {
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
                }
            }

            if (!isSearchMode && activeTab == TAB_SCHEDULE) {
                item(key = "anime_schedule_filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
                    }
                }
            }

            if (!isSearchMode && activeTab == TAB_MY_LIST && session.isLoggedIn) {
                item(key = "anime_mylist_filters") {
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
                }
            }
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
                                modifier = Modifier.fillMaxWidth(),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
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
