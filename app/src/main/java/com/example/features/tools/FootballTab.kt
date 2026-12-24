package com.example.features.tools

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsSoccer
import androidx.compose.material.icons.rounded.Stadium
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.UnfoldLess
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import com.example.core.data.SettingsStore
import com.example.core.data.UserSettings
import com.example.core.notifications.NotificationHelper
import com.example.core.sports.FavoriteTeam
import com.example.core.sports.FavoriteTeamsStore
import com.example.core.sports.FootballEngine
import com.example.core.sports.FootballMatch
import com.example.core.sports.FootballMatchDetail
import com.example.core.sports.FootballNotificationManager
import com.example.core.sports.FootballStatsEngine
import com.example.core.sports.FootballTeam
import com.example.core.sports.GoogleFootballSync
import com.example.core.sports.HighlightlyFootballClient
import com.example.core.sports.LeagueStandingsTable
import com.example.core.sports.LeagueStatsBundle
import com.example.core.sports.MatchKeyEvent
import com.example.core.sports.MatchStatRow
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.IncomeEmerald
import com.example.ui.theme.LiquidGlassBadge
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.LocalLiquidGlassConfig
import com.example.ui.theme.WarningAmber
import com.example.ui.theme.ensureReadableAccent
import com.example.ui.theme.harmoniSearchFieldColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

private data class MatchDayOption(
    val offsetDays: Int,
    val dayLabel: String,
    val dateNumber: String,
    val dateParam: String
)

private fun buildDayOptions(centerOffset: Int): List<MatchDayOption> {
    val dayFmt = SimpleDateFormat("EEE", Locale.forLanguageTag("id-ID"))
    val numFmt = SimpleDateFormat("d/M", Locale.US)
    return (-2..4).map { delta ->
        val offset = centerOffset + delta
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, offset)
        }
        val label = when (offset) {
            -1 -> "Kemarin"
            0 -> "Hari ini"
            1 -> "Besok"
            else -> dayFmt.format(cal.time).replaceFirstChar { it.uppercase() }
        }
        MatchDayOption(
            offsetDays = offset,
            dayLabel = label,
            dateNumber = numFmt.format(cal.time),
            dateParam = FootballEngine.formatDateParam(cal.timeInMillis)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FootballTab(
    bottomPadding: Dp,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val followedIds by FootballNotificationManager.followedIds.collectAsStateWithLifecycle()
    val favoriteTeams by FavoriteTeamsStore.favorites.collectAsStateWithLifecycle()
    val autoNotifyEnabled by FavoriteTeamsStore.autoNotifyEnabled.collectAsStateWithLifecycle()
    val masterApiEnabled by FootballEngine.masterApiEnabledFlow.collectAsStateWithLifecycle()
    val settingsStore = remember(context) { SettingsStore(context) }
    val userSettings by settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = UserSettings())
    var showFootballPasscodeDialog by remember { mutableStateOf(false) }
    var showFavoritePicker by remember { mutableStateOf(false) }
    var pendingFollowMatch by remember { mutableStateOf<FootballMatch?>(null) }
    var pendingEnableAutoNotify by remember { mutableStateOf(false) }

    val notifPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val pending = pendingFollowMatch
        val enableAuto = pendingEnableAutoNotify
        pendingFollowMatch = null
        pendingEnableAutoNotify = false
        if (granted && pending != null) {
            val enabled = FootballNotificationManager.toggleFollow(context, pending)
            val msg = if (enabled) {
                "Pengingat kick-off & notifikasi gol aktif untuk ${pending.home.shortName} vs ${pending.away.shortName}"
            } else {
                "Notifikasi dimatikan untuk ${pending.home.shortName} vs ${pending.away.shortName}"
            }
            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
        } else if (granted && enableAuto) {
            FavoriteTeamsStore.setAutoNotifyEnabled(context, true)
            Toast.makeText(context, "Notifikasi otomatis tim favorit diaktifkan", Toast.LENGTH_SHORT).show()
        } else if (!granted) {
            Toast.makeText(
                context,
                "Izin notifikasi diperlukan untuk pengingat kick-off & gol",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun handleToggleFollow(match: FootballMatch) {
        val alreadyFollowed = FootballNotificationManager.isFollowed(context, match)
        if (!alreadyFollowed &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context)
        ) {
            pendingFollowMatch = match
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        val enabled = FootballNotificationManager.toggleFollow(context, match)
        val msg = if (enabled) {
            "Pengingat kick-off & notifikasi gol aktif untuk ${match.home.shortName} vs ${match.away.shortName}"
        } else {
            "Notifikasi dimatikan untuk ${match.home.shortName} vs ${match.away.shortName}"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun handleToggleAutoNotify() {
        val next = !autoNotifyEnabled
        if (next &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context)
        ) {
            pendingEnableAutoNotify = true
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        FavoriteTeamsStore.setAutoNotifyEnabled(context, next)
        val msg = if (next) {
            "Notifikasi otomatis tim favorit aktif (15 menit sebelum kick-off)"
        } else {
            "Notifikasi otomatis tim favorit dijeda"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    fun handleToggleFavoriteTeam(teamName: String, shortName: String, logoUrl: String, leagueSlug: String) {
        val added = FavoriteTeamsStore.toggleFavorite(
            context = context,
            name = teamName,
            shortName = shortName,
            logoUrl = logoUrl,
            leagueSlug = leagueSlug
        )
        if (added &&
            autoNotifyEnabled &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasNotificationPermission(context)
        ) {
            pendingEnableAutoNotify = true
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val msg = if (added) {
            "$shortName ditambahkan ke Favorit • pengingat kick-off otomatis aktif"
        } else {
            "$shortName dihapus dari Tim Favorit"
        }
        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
    }

    LaunchedEffect(Unit) {
        FootballNotificationManager.getFollowedIds(context)
        FavoriteTeamsStore.ensureLoaded(context)
    }

    var subMode by remember { mutableIntStateOf(0) } // 0 = Jadwal, 1 = Klasemen & Statistik
    var standingsSubTab by remember { mutableIntStateOf(0) } // 0 = Tabel, 1 = Statistik
    var selectedLeagueSlug by remember { mutableStateOf(FootballEngine.ALL_LEAGUES_SLUG) }
    var leaguePickerExpanded by remember { mutableStateOf(false) }
    var dayCenterOffset by remember { mutableIntStateOf(0) }
    var selectedDayOffset by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    // Status sync filter: 0 = Semua (Sinkron Online), 1 = Live, 2 = Selesai, 3 = Akan Datang, 4 = Per Tanggal, 5 = Favorit
    var statusFilter by remember { mutableIntStateOf(0) }
    var refreshCounter by remember { mutableIntStateOf(0) }
    var lastHandledRefresh by remember { mutableIntStateOf(0) }
    var isPullRefreshing by remember { mutableStateOf(false) }

    var matches by remember { mutableStateOf<List<FootballMatch>>(emptyList()) }
    var isFallbackNearest by remember { mutableStateOf(false) }
    var fallbackNote by remember { mutableStateOf("") }
    var activeSourcesUsed by remember { mutableStateOf<List<String>>(emptyList()) }
    var isFromCache by remember { mutableStateOf(false) }
    var isLoadingMatches by remember { mutableStateOf(true) }
    var matchesError by remember { mutableStateOf<String?>(null) }

    var groupByStatus by remember { mutableStateOf(false) }
    var collapsedSections by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedStatsIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var loadingStatsIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var matchStatsCache by remember { mutableStateOf<Map<String, List<MatchStatRow>>>(emptyMap()) }
    var matchStatsError by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    fun toggleMatchCardStats(match: FootballMatch) {
        val id = match.id
        if (id in expandedStatsIds) {
            expandedStatsIds = expandedStatsIds - id
            return
        }
        expandedStatsIds = expandedStatsIds + id
        if (matchStatsCache.containsKey(id) || id in loadingStatsIds) return
        loadingStatsIds = loadingStatsIds + id
        matchStatsError = matchStatsError - id
        scope.launch {
            val res = FootballEngine.fetchMatchDetail(match)
            res.onSuccess { d ->
                matchStatsCache = matchStatsCache + (id to d.stats)
            }.onFailure { err ->
                matchStatsError = matchStatsError + (id to (err.message ?: "Statistik tidak tersedia"))
            }
            loadingStatsIds = loadingStatsIds - id
        }
    }

    var standingsTable by remember { mutableStateOf<LeagueStandingsTable?>(null) }
    var isLoadingStandings by remember { mutableStateOf(false) }
    var standingsError by remember { mutableStateOf<String?>(null) }

    var leagueStats by remember { mutableStateOf<LeagueStatsBundle?>(null) }
    var isLoadingStats by remember { mutableStateOf(false) }
    var statsError by remember { mutableStateOf<String?>(null) }

    var activeDetailMatch by remember { mutableStateOf<FootballMatch?>(null) }
    var matchDetail by remember { mutableStateOf<FootballMatchDetail?>(null) }
    var isLoadingDetail by remember { mutableStateOf(false) }
    var detailError by remember { mutableStateOf<String?>(null) }

    val dayOptions = remember(dayCenterOffset) { buildDayOptions(dayCenterOffset) }
    val selectedDateParam = remember(selectedDayOffset) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            add(Calendar.DAY_OF_YEAR, selectedDayOffset)
        }
        FootballEngine.formatDateParam(cal.timeInMillis)
    }

    val useOnlineStatusBundle = statusFilter != 4

    LaunchedEffect(masterApiEnabled, selectedLeagueSlug, selectedDateParam, refreshCounter, subMode, standingsSubTab, useOnlineStatusBundle) {
        if (!masterApiEnabled) {
            isLoadingMatches = false
            isLoadingStandings = false
            isLoadingStats = false
            isPullRefreshing = false
            matchesError = null
            standingsError = null
            statsError = null
            return@LaunchedEffect
        }
        when (subMode) {
            0 -> {
                val forceRefresh = refreshCounter != lastHandledRefresh
                if (forceRefresh) {
                    lastHandledRefresh = refreshCounter
                    FootballEngine.invalidateScheduleCache()
                }
                isLoadingMatches = true
                matchesError = null
                if (useOnlineStatusBundle) {
                    val res = FootballEngine.syncMatchesByStatus(
                        leagueSlug = selectedLeagueSlug,
                        windowPastDays = 5,
                        windowFutureDays = 10,
                        forceRefresh = forceRefresh
                    )
                    res.onSuccess { bundle ->
                        matches = bundle.all
                        isFallbackNearest = bundle.isFallbackNearest
                        fallbackNote = bundle.note
                        activeSourcesUsed = bundle.sourcesUsed
                        isFromCache = bundle.fromCache
                        matchesError = null
                        FootballNotificationManager.checkAndNotifyGoals(context, bundle.all)
                    }.onFailure { err ->
                        matches = emptyList()
                        isFallbackNearest = false
                        fallbackNote = ""
                        activeSourcesUsed = emptyList()
                        isFromCache = false
                        matchesError = err.message ?: "Gagal menyinkronkan pertandingan"
                    }
                } else {
                    val res = FootballEngine.fetchMatchesSmart(
                        leagueSlug = selectedLeagueSlug,
                        dateParam = selectedDateParam,
                        selectedDayOffset = selectedDayOffset,
                        forceNearestWeek = false,
                        forceRefresh = forceRefresh
                    )
                    res.onSuccess { fetch ->
                        matches = fetch.matches
                        isFallbackNearest = fetch.isFallbackNearest
                        fallbackNote = fetch.note
                        activeSourcesUsed = fetch.sourcesUsed
                        isFromCache = fetch.fromCache
                        matchesError = null
                        FootballNotificationManager.checkAndNotifyGoals(context, fetch.matches)
                    }.onFailure { err ->
                        matches = emptyList()
                        isFallbackNearest = false
                        fallbackNote = ""
                        activeSourcesUsed = emptyList()
                        isFromCache = false
                        matchesError = err.message ?: "Gagal memuat jadwal pertandingan"
                    }
                }
                isLoadingMatches = false
                isPullRefreshing = false
            }
            else -> {
                if (standingsSubTab == 0) {
                    isLoadingStandings = true
                    standingsError = null
                    val res = FootballEngine.fetchLeagueStandingsTable(selectedLeagueSlug)
                    res.onSuccess { table ->
                        standingsTable = table
                        standingsError = null
                    }.onFailure { err ->
                        standingsTable = null
                        standingsError = err.message ?: "Gagal memuat klasemen liga"
                    }
                    isLoadingStandings = false
                } else {
                    isLoadingStats = true
                    statsError = null
                    val res = FootballStatsEngine.fetchLeagueStats(selectedLeagueSlug)
                    res.onSuccess { bundle ->
                        leagueStats = bundle
                        statsError = null
                    }.onFailure { err ->
                        leagueStats = null
                        statsError = err.message ?: "Gagal memuat statistik liga"
                    }
                    isLoadingStats = false
                }
                isPullRefreshing = false
            }
        }
    }

    val liveCount = remember(matches) { matches.count { it.isLive } }
    val finishedCount = remember(matches) { matches.count { it.isFinished } }
    val upcomingCount = remember(matches) { matches.count { !it.isLive && !it.isFinished } }
    val favoriteMatchCount = remember(matches, favoriteTeams) {
        matches.count { FavoriteTeamsStore.matchesFavorite(it, favoriteTeams) }
    }

    // Automatically schedule kick-off alerts for any upcoming/live match involving favorite teams
    LaunchedEffect(matches, favoriteTeams, autoNotifyEnabled) {
        if (matches.isNotEmpty() && favoriteTeams.isNotEmpty() && autoNotifyEnabled) {
            val scheduled = FootballNotificationManager.syncFavoriteTeamAlerts(
                context = context,
                matches = matches,
                favorites = favoriteTeams,
                autoNotifyEnabled = autoNotifyEnabled
            )
            if (scheduled > 0) {
                Toast.makeText(
                    context,
                    "$scheduled pengingat laga tim favorit dijadwalkan otomatis",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // Efficient real-time auto-polling: uses lightweight live/today endpoint refresh (~3-5 requests)
    // every 30s instead of re-downloading multi-day windows across all leagues.
    LaunchedEffect(masterApiEnabled, followedIds, selectedLeagueSlug, selectedDateParam, useOnlineStatusBundle, subMode, liveCount) {
        if (!masterApiEnabled) return@LaunchedEffect
        if (subMode == 0 && (liveCount > 0 || followedIds.isNotEmpty())) {
            while (true) {
                delay(30_000L)
                if (useOnlineStatusBundle) {
                    FootballEngine.refreshLiveMatches(selectedLeagueSlug, matches).onSuccess { bundle ->
                        if (bundle.all.isNotEmpty()) {
                            matches = bundle.all
                            activeSourcesUsed = bundle.sourcesUsed
                            isFromCache = false
                            FootballNotificationManager.checkAndNotifyGoals(context, bundle.all)
                        }
                    }
                } else {
                    FootballEngine.fetchMatchesSmart(
                        leagueSlug = selectedLeagueSlug,
                        dateParam = selectedDateParam,
                        selectedDayOffset = selectedDayOffset,
                        forceNearestWeek = false,
                        forceRefresh = true
                    ).onSuccess { fetch ->
                        if (fetch.matches.isNotEmpty()) {
                            matches = fetch.matches
                            activeSourcesUsed = fetch.sourcesUsed
                            isFromCache = false
                            FootballNotificationManager.checkAndNotifyGoals(context, fetch.matches)
                        }
                    }
                }
            }
        } else if (subMode == 1 && (standingsTable?.liveMatchCount ?: 0) > 0) {
            while (true) {
                delay(60_000L)
                FootballEngine.fetchLeagueStandingsTable(selectedLeagueSlug).onSuccess { table ->
                    standingsTable = table
                }
            }
        }
    }

    val filteredMatches = remember(matches, searchQuery, statusFilter, favoriteTeams) {
        val q = searchQuery.trim()
        val list = matches.filter { m ->
            val passStatus = when (statusFilter) {
                1 -> m.isLive
                2 -> m.isFinished
                3 -> !m.isLive && !m.isFinished
                5 -> FavoriteTeamsStore.matchesFavorite(m, favoriteTeams)
                else -> true
            }
            val passSearch = q.isEmpty() ||
                m.home.name.contains(q, true) ||
                m.home.shortName.contains(q, true) ||
                m.away.name.contains(q, true) ||
                m.away.shortName.contains(q, true) ||
                m.leagueName.contains(q, true) ||
                m.venue.contains(q, true)
            passStatus && passSearch
        }
        when (statusFilter) {
            2 -> list.sortedByDescending { it.kickoffMillis }
            3, 5 -> list.sortedBy { it.kickoffMillis }
            else -> list.sortedWith(
                compareByDescending<FootballMatch> { FavoriteTeamsStore.matchesFavorite(it, favoriteTeams) }
                    .thenBy { FootballEngine.leagueRank(it.leagueSlug) }
                    .thenByDescending { it.isLive }
                    .thenBy { it.kickoffMillis }
            )
        }
    }

    val groupedSections = remember(filteredMatches, groupByStatus) {
        if (groupByStatus) {
            buildList {
                val live = filteredMatches.filter { it.isLive }
                val upcoming = filteredMatches.filter { !it.isLive && !it.isFinished }.sortedBy { it.kickoffMillis }
                val finished = filteredMatches.filter { it.isFinished }.sortedByDescending { it.kickoffMillis }
                if (live.isNotEmpty()) add(Triple("status_live", "Sedang Berlangsung", live))
                if (upcoming.isNotEmpty()) add(Triple("status_upcoming", "Akan Datang", upcoming))
                if (finished.isNotEmpty()) add(Triple("status_finished", "Selesai", finished))
            }
        } else {
            filteredMatches
                .groupBy { it.leagueSlug }
                .entries
                .sortedWith(
                    compareBy<Map.Entry<String, List<FootballMatch>>> { FootballEngine.leagueRank(it.key) }
                        .thenBy { it.value.firstOrNull()?.leagueName ?: it.key }
                )
                .map { (slug, list) ->
                    val name = list.firstOrNull()?.leagueName ?: slug
                    Triple("league_$slug", name, list)
                }
        }
    }

    val allSectionKeys = remember(groupedSections) { groupedSections.map { it.first }.toSet() }
    val allCollapsed = allSectionKeys.isNotEmpty() && allSectionKeys.all { it in collapsedSections }

    PullToRefreshBox(
        isRefreshing = isPullRefreshing,
        onRefresh = {
            if (!masterApiEnabled) {
                isPullRefreshing = false
                Toast.makeText(
                    context,
                    "Aktifkan API Jadwal Bola terlebih dahulu untuk memuat ulang data",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                isPullRefreshing = true
                refreshCounter++
            }
        },
        modifier = modifier
            .fillMaxSize()
            .testTag("football_pull_to_refresh")
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = bottomPadding + 28.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header row: Jadwal / Klasemen & Statistik (pull down to refresh)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        item {
                            FilterChip(
                                selected = subMode == 0,
                                onClick = { subMode = 0 },
                                leadingIcon = {
                                    Icon(Icons.Rounded.SportsSoccer, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Jadwal", maxLines = 1) },
                                modifier = Modifier.testTag("football_mode_schedule")
                            )
                        }
                        item {
                            FilterChip(
                                selected = subMode == 1,
                                onClick = {
                                    subMode = 1
                                    if (selectedLeagueSlug == FootballEngine.ALL_LEAGUES_SLUG) {
                                        selectedLeagueSlug = "uefa.champions"
                                    }
                                },
                                leadingIcon = {
                                    Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Klasemen & Statistik", maxLines = 1) },
                                modifier = Modifier.testTag("football_mode_standings")
                            )
                        }
                    }
                }
            }

        // Inline search bar for fast match, team, league & stadium lookup
        if (subMode == 0) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            "Cari klub, liga, atau stadion...",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = cs.primary
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.testTag("football_search_clear")
                            ) {
                                Icon(
                                    Icons.Rounded.Close,
                                    contentDescription = "Hapus pencarian",
                                    tint = cs.onSurfaceVariant
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    colors = harmoniSearchFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("football_search_input")
                )
            }
        }

        // Favorite Teams strip + auto-notification control
        item {
            FavoriteTeamsStrip(
                favorites = favoriteTeams,
                autoNotifyEnabled = autoNotifyEnabled,
                favoriteFilterActive = statusFilter == 5,
                onToggleFavoriteFilter = {
                    statusFilter = if (statusFilter == 5) 0 else 5
                },
                onToggleAutoNotify = { handleToggleAutoNotify() },
                onOpenPicker = { showFavoritePicker = true },
                onRemoveTeam = { team ->
                    FavoriteTeamsStore.removeFavorite(context, team.key)
                    if (favoriteTeams.size <= 1 && statusFilter == 5) statusFilter = 0
                    Toast.makeText(context, "${team.shortName} dihapus dari Favorit", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // Collapsible downward league selector (Premier League / EPL at top)
        item {
            val visibleLeagues = remember(subMode) {
                if (subMode == 0) FootballEngine.LEAGUES else {
                    FootballEngine.LEAGUES.filter { it.slug != FootballEngine.ALL_LEAGUES_SLUG }
                }
            }
            val selectedLeague = remember(visibleLeagues, selectedLeagueSlug) {
                visibleLeagues.firstOrNull { it.slug == selectedLeagueSlug } ?: visibleLeagues.first()
            }
            val chevronRotation by animateFloatAsState(
                targetValue = if (leaguePickerExpanded) 180f else 0f,
                animationSpec = spring(stiffness = 450f, dampingRatio = 0.78f),
                label = "league_picker_chevron"
            )

            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                padding = 0.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clickable { leaguePickerExpanded = !leaguePickerExpanded }
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                        .testTag("football_league_dropdown"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(cs.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pilih Liga",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1
                            )
                            Text(
                                text = selectedLeague.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LiquidGlassBadge(
                            text = selectedLeague.shortName,
                            color = cs.primary
                        )
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (leaguePickerExpanded) "Ciutkan daftar liga" else "Buka daftar liga",
                            tint = cs.onSurfaceVariant,
                            modifier = Modifier
                                .size(22.dp)
                                .rotate(chevronRotation)
                        )
                    }
                }

                AnimatedVisibility(
                    visible = leaguePickerExpanded,
                    enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        HorizontalDivider(
                            color = cs.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                        visibleLeagues.forEach { league ->
                            val isSelected = selectedLeagueSlug == league.slug
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(
                                        if (isSelected) cs.primary.copy(alpha = 0.14f) else Color.Transparent
                                    )
                                    .border(
                                        width = if (isSelected) 1.dp else 0.dp,
                                        color = if (isSelected) cs.primary.copy(alpha = 0.36f) else Color.Transparent,
                                        shape = RoundedCornerShape(12.dp)
                                    )
                                    .clickable {
                                        selectedLeagueSlug = league.slug
                                        leaguePickerExpanded = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                    .testTag("football_league_${league.slug}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isSelected) Icons.Rounded.Check else Icons.Rounded.SportsSoccer,
                                        contentDescription = null,
                                        tint = if (isSelected) cs.primary else cs.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = league.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) cs.primary else cs.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = league.shortName,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) cs.primary else cs.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        if (subMode == 0) {
            // 7-Day FotMob-style Date Selector
            item {
                LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 8.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                dayCenterOffset -= 3
                                selectedDayOffset = dayCenterOffset
                                statusFilter = 4
                            },
                            modifier = Modifier.testTag("football_date_prev")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Hari sebelumnya",
                                tint = cs.onSurface
                            )
                        }
                        LazyRow(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(dayOptions, key = { it.offsetDays }) { opt ->
                                val selected = statusFilter == 4 && opt.offsetDays == selectedDayOffset
                                Column(
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (selected) cs.primary.copy(alpha = 0.16f) else Color.Transparent)
                                        .border(
                                            width = if (selected) 1.dp else 0.dp,
                                            color = if (selected) cs.primary else Color.Transparent,
                                            shape = RoundedCornerShape(12.dp)
                                        )
                                        .clickable {
                                            selectedDayOffset = opt.offsetDays
                                            statusFilter = 4
                                        }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("football_day_${opt.dateParam}"),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = opt.dayLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) cs.primary else cs.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = opt.dateNumber,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (selected) cs.primary else cs.onSurface,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                dayCenterOffset += 3
                                selectedDayOffset = dayCenterOffset
                                statusFilter = 4
                            },
                            modifier = Modifier.testTag("football_date_next")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Hari berikutnya",
                                tint = cs.onSurface
                            )
                        }
                    }
                }
            }

            // Online Status Sync Pills: Semua / Live / Selesai / Akan Datang
            item {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    item {
                        FilterChip(
                            selected = statusFilter == 0,
                            onClick = { statusFilter = 0 },
                            label = { Text("Semua (${matches.size})", maxLines = 1) },
                            modifier = Modifier.testTag("football_filter_all")
                        )
                    }
                    if (favoriteTeams.isNotEmpty()) {
                        item {
                            FilterChip(
                                selected = statusFilter == 5,
                                onClick = { statusFilter = if (statusFilter == 5) 0 else 5 },
                                leadingIcon = {
                                    Icon(
                                        Icons.Rounded.Star,
                                        contentDescription = null,
                                        tint = ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark),
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                label = { Text("Favorit ($favoriteMatchCount)", maxLines = 1) },
                                modifier = Modifier.testTag("football_favorite_filter")
                            )
                        }
                    }
                    item {
                        FilterChip(
                            selected = statusFilter == 1,
                            onClick = { statusFilter = 1 },
                            label = { Text("Live ($liveCount)", maxLines = 1) },
                            modifier = Modifier.testTag("football_live_filter")
                        )
                    }
                    item {
                        FilterChip(
                            selected = statusFilter == 2,
                            onClick = { statusFilter = 2 },
                            label = { Text("Selesai ($finishedCount)", maxLines = 1) },
                            modifier = Modifier.testTag("football_finished_filter")
                        )
                    }
                    item {
                        FilterChip(
                            selected = statusFilter == 3,
                            onClick = { statusFilter = 3 },
                            label = { Text("Akan Datang ($upcomingCount)", maxLines = 1) },
                            modifier = Modifier.testTag("football_upcoming_filter")
                        )
                    }
                }
            }

            if (isFallbackNearest && fallbackNote.isNotBlank() && !isLoadingMatches) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.primary.copy(alpha = 0.12f))
                            .border(1.dp, cs.primary.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = fallbackNote,
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.primary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            when {
                !masterApiEnabled -> {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 24.dp) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .background(cs.primary.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SportsSoccer,
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Text(
                                    text = "API Jadwal Bola Nonaktif",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onSurface,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "Dimatikan secara default untuk menghemat kuota & baterai saat tidak menggunakan jadwal sepak bola. Aktifkan kapan saja di sini atau melalui Pengaturan.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                                Button(
                                    onClick = { showFootballPasscodeDialog = true },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("football_enable_api_btn")
                                ) {
                                    Icon(Icons.Rounded.SportsSoccer, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Aktifkan API Jadwal Bola")
                                }
                                if (showFootballPasscodeDialog) {
                                    FootballApiPasscodeDialog(
                                        storedHashHex = userSettings.footballApiPasscodeHash,
                                        storedSaltHex = userSettings.footballApiPasscodeSalt,
                                        onSetupPasscode = { hash, salt ->
                                            scope.launch {
                                                settingsStore.saveFootballApiPasscodeHash(hash, salt)
                                            }
                                        },
                                        onVerified = {
                                            showFootballPasscodeDialog = false
                                            FootballEngine.setMasterApiEnabled(true)
                                            scope.launch {
                                                settingsStore.setFootballApiMasterEnabled(true)
                                            }
                                            Toast.makeText(context, "API Jadwal Bola diaktifkan", Toast.LENGTH_SHORT).show()
                                        },
                                        onDismiss = { showFootballPasscodeDialog = false }
                                    )
                                }
                            }
                        }
                    }
                }
                isLoadingMatches -> {
                    item {
                        LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 28.dp) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                                Text("Menyinkronkan laga selesai, live & mendatang...", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                matchesError != null -> {
                    item {
                        FootballStatusCard(
                            icon = Icons.Rounded.WifiOff,
                            title = "Tidak dapat memuat jadwal",
                            subtitle = "Pastikan koneksi internet aktif lalu coba muat ulang. (${matchesError})",
                            onRetry = { refreshCounter++ }
                        )
                    }
                }
                groupedSections.isEmpty() -> {
                    item {
                        val hasClientFilter = searchQuery.isNotBlank()
                        FootballStatusCard(
                            icon = Icons.Rounded.SportsSoccer,
                            title = "Tidak ada pertandingan",
                            subtitle = when {
                                searchQuery.isNotBlank() ->
                                    "Tidak ada laga yang cocok dengan \"$searchQuery\". Coba kata kunci lain atau geser ke bawah untuk muat ulang."
                                selectedLeagueSlug == "idn.1" && !HighlightlyFootballClient.isConfigured && !FootballEngine.hasAnyConfiguredApi ->
                                    "Liga 1 Indonesia didukung melalui TheSportsDB v1, Highlightly, dan API-Football v3."
                                statusFilter == 1 -> "Belum ada laga yang sedang berlangsung saat ini."
                                statusFilter == 2 -> "Belum ada hasil laga selesai pada rentang waktu ini."
                                statusFilter == 3 -> "Belum ada jadwal mendatang pada rentang waktu ini."
                                statusFilter == 5 -> "Belum ada jadwal tim favoritmu di rentang hari ini. Coba tambah klub lain atau geser ke bawah untuk muat ulang."
                                else -> "Tidak ada jadwal tercatat untuk liga dan filter ini. Geser ke bawah untuk menyinkron ulang."
                            },
                            onRetry = {
                                if (hasClientFilter) {
                                    searchQuery = ""
                                } else {
                                    refreshCounter++
                                }
                            }
                        )
                    }
                }
                else -> {
                    // Section grouping & global Collapse/Expand control bar + active multi-API badge
                    item(key = "section_controls_bar") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    onClick = { groupByStatus = !groupByStatus },
                                    shape = RoundedCornerShape(12.dp),
                                    color = cs.surfaceContainerHigh.copy(alpha = 0.72f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        1.dp,
                                        cs.outlineVariant.copy(alpha = 0.45f)
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("football_group_mode_toggle")
                                ) {
                                    Text(
                                        text = if (groupByStatus) "Per Status" else "Per Liga",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        maxLines = 1
                                    )
                                }
                                if (activeSourcesUsed.isNotEmpty()) {
                                    val srcLabel = buildString {
                                        append(activeSourcesUsed.joinToString("·"))
                                        if (isFromCache) append(" • Cache")
                                    }
                                    LiquidGlassBadge(
                                        text = srcLabel,
                                        color = if (isFromCache) cs.onSurfaceVariant else IncomeEmerald
                                    )
                                }
                            }
                            Surface(
                                onClick = {
                                    collapsedSections = if (allCollapsed) {
                                        collapsedSections - allSectionKeys
                                    } else {
                                        collapsedSections + allSectionKeys
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = cs.primary.copy(alpha = 0.14f),
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    cs.primary.copy(alpha = 0.30f)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("football_toggle_collapse_all")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = if (allCollapsed) Icons.Rounded.UnfoldMore else Icons.Rounded.UnfoldLess,
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (allCollapsed) "Bentangkan" else "Ciutkan",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = cs.primary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    groupedSections.forEach { (sectionKey, sectionTitle, sectionMatches) ->
                        val isCollapsed = sectionKey in collapsedSections
                        val sectionLiveCount = sectionMatches.count { it.isLive }
                        val hasFavoriteInSection = favoriteTeams.isNotEmpty() &&
                            sectionMatches.any { FavoriteTeamsStore.matchesFavorite(it, favoriteTeams) }

                        item(key = "hdr_$sectionKey") {
                            CollapsibleMatchSectionHeader(
                                title = sectionTitle,
                                matchCount = sectionMatches.size,
                                liveCount = sectionLiveCount,
                                hasFavorite = hasFavoriteInSection,
                                isCollapsed = isCollapsed,
                                onToggle = {
                                    collapsedSections = if (isCollapsed) {
                                        collapsedSections - sectionKey
                                    } else {
                                        collapsedSections + sectionKey
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("football_section_hdr_$sectionKey")
                            )
                        }
                        if (!isCollapsed) {
                            items(sectionMatches, key = { "${sectionKey}_${it.leagueSlug}_${it.id}" }) { match ->
                                val isFollowed = followedIds.contains(FootballNotificationManager.matchKey(match))
                                val isFavoriteMatch = FavoriteTeamsStore.matchesFavorite(match, favoriteTeams)
                                FootballMatchCard(
                                    match = match,
                                    showDateBadge = useOnlineStatusBundle || isFallbackNearest,
                                    isFollowed = isFollowed,
                                    isFavoriteMatch = isFavoriteMatch,
                                    isStatsExpanded = match.id in expandedStatsIds,
                                    isLoadingStats = match.id in loadingStatsIds,
                                    statsRows = matchStatsCache[match.id],
                                    statsError = matchStatsError[match.id],
                                    onToggleStats = { toggleMatchCardStats(match) },
                                    onToggleFollow = { handleToggleFollow(match) },
                                    onClick = {
                                        activeDetailMatch = match
                                        matchDetail = null
                                        detailError = null
                                        isLoadingDetail = true
                                        scope.launch {
                                            val res = FootballEngine.fetchMatchDetail(match)
                                            res.onSuccess { d ->
                                                matchDetail = d
                                                if (d.stats.isNotEmpty()) {
                                                    matchStatsCache = matchStatsCache + (match.id to d.stats)
                                                }
                                            }.onFailure { detailError = it.message ?: "Gagal memuat detail" }
                                            isLoadingDetail = false
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Merged Klasemen & Statistik switcher
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = standingsSubTab == 0,
                        onClick = { standingsSubTab = 0 },
                        leadingIcon = {
                            Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Tabel Klasemen", maxLines = 1) },
                        modifier = Modifier.testTag("football_standings_sub_table")
                    )
                    FilterChip(
                        selected = standingsSubTab == 1,
                        onClick = { standingsSubTab = 1 },
                        leadingIcon = {
                            Icon(Icons.Rounded.Leaderboard, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        label = { Text("Statistik", maxLines = 1) },
                        modifier = Modifier.testTag("football_standings_sub_stats")
                    )
                }
            }

            if (standingsSubTab == 0) {
                when {
                    !masterApiEnabled -> {
                        item {
                            FootballStatusCard(
                                icon = Icons.Rounded.SportsSoccer,
                                title = "API Jadwal Bola Nonaktif",
                                subtitle = "Aktifkan API Jadwal Bola di menu Pengaturan atau pada tab Jadwal untuk memuat klasemen.",
                                onRetry = null
                            )
                        }
                    }
                    isLoadingStandings -> {
                        item {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 28.dp) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                                    Text("Memuat klasemen...", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    standingsError != null -> {
                        item {
                            FootballStatusCard(
                                icon = Icons.Rounded.WifiOff,
                                title = "Tidak dapat memuat klasemen",
                                subtitle = "Periksa koneksi internet Anda lalu coba lagi. ($standingsError)",
                                onRetry = { refreshCounter++ }
                            )
                        }
                    }
                    standingsTable == null || standingsTable!!.rows.isEmpty() -> {
                        item {
                            FootballStatusCard(
                                icon = Icons.Rounded.EmojiEvents,
                                title = "Klasemen belum tersedia",
                                subtitle = if (selectedLeagueSlug == "idn.1" && !HighlightlyFootballClient.isConfigured) {
                                    "Klasemen Liga 1 Indonesia didukung melalui Highlightly API. Aktifkan HIGHLIGHTLY_API_KEY di panel Secrets AI Studio."
                                } else {
                                    "Pilih liga lain seperti Liga 1 Indonesia, Premier League, LaLiga, Serie A, atau Bundesliga."
                                },
                                onRetry = { refreshCounter++ }
                            )
                        }
                    }
                    else -> {
                        item {
                            FootballStandingsSection(
                                table = standingsTable!!,
                                onRefresh = { refreshCounter++ }
                            )
                        }
                    }
                }
            } else {
                when {
                    !masterApiEnabled -> {
                        item {
                            FootballStatusCard(
                                icon = Icons.Rounded.SportsSoccer,
                                title = "API Jadwal Bola Nonaktif",
                                subtitle = "Aktifkan API Jadwal Bola di menu Pengaturan atau pada tab Jadwal untuk memuat statistik.",
                                onRetry = null
                            )
                        }
                    }
                    isLoadingStats -> {
                        item {
                            LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 28.dp) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                                    Text("Memuat top skor, assist & statistik...", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    statsError != null -> {
                        item {
                            FootballStatusCard(
                                icon = Icons.Rounded.WifiOff,
                                title = "Tidak dapat memuat statistik",
                                subtitle = "Periksa koneksi internet Anda lalu coba lagi. ($statsError)",
                                onRetry = { refreshCounter++ }
                            )
                        }
                    }
                    else -> {
                        item {
                            val activeLeagueName = FootballEngine.LEAGUES
                                .firstOrNull { it.slug == selectedLeagueSlug }?.name ?: selectedLeagueSlug
                            FootballLeagueStatsSection(
                                bundle = leagueStats,
                                leagueName = activeLeagueName
                            )
                        }
                    }
                }
            }
        }
    }
    }

    activeDetailMatch?.let { match ->
        val isFollowed = followedIds.contains(FootballNotificationManager.matchKey(match))
        val isHomeFav = FavoriteTeamsStore.isTeamFavorite(match.home.name, favoriteTeams) ||
            FavoriteTeamsStore.isTeamFavorite(match.home.shortName, favoriteTeams)
        val isAwayFav = FavoriteTeamsStore.isTeamFavorite(match.away.name, favoriteTeams) ||
            FavoriteTeamsStore.isTeamFavorite(match.away.shortName, favoriteTeams)
        MatchDetailDialog(
            match = match,
            detail = matchDetail,
            isLoading = isLoadingDetail,
            error = detailError,
            isFollowed = isFollowed,
            isHomeFavorite = isHomeFav,
            isAwayFavorite = isAwayFav,
            onToggleHomeFavorite = {
                handleToggleFavoriteTeam(match.home.name, match.home.shortName, match.home.logoUrl, match.leagueSlug)
            },
            onToggleAwayFavorite = {
                handleToggleFavoriteTeam(match.away.name, match.away.shortName, match.away.logoUrl, match.leagueSlug)
            },
            onToggleFollow = { handleToggleFollow(match) },
            onDismiss = { activeDetailMatch = null }
        )
    }

    if (showFavoritePicker) {
        FavoriteTeamsPickerDialog(
            favorites = favoriteTeams,
            matches = matches,
            onToggleTeam = { team ->
                handleToggleFavoriteTeam(team.name, team.shortName, team.logoUrl, team.leagueSlug)
            },
            onDismiss = { showFavoritePicker = false }
        )
    }
}

@Composable
private fun CollapsibleMatchSectionHeader(
    title: String,
    matchCount: Int,
    liveCount: Int,
    hasFavorite: Boolean,
    isCollapsed: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val chevronRotation by animateFloatAsState(
        targetValue = if (isCollapsed) 0f else 180f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "match_section_chevron"
    )

    LiquidGlassCard(
        modifier = modifier.minimumInteractiveComponentSize(),
        tintColor = when {
            liveCount > 0 -> ExpenseRose.copy(alpha = 0.10f)
            isCollapsed -> cs.surfaceContainerHigh.copy(alpha = 0.45f)
            else -> null
        },
        glowBorder = liveCount > 0,
        padding = 0.dp,
        onClick = onToggle
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (liveCount > 0) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(ExpenseRose)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (hasFavorite) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Mengandung tim favorit",
                        tint = ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark),
                        modifier = Modifier.size(15.dp)
                    )
                }
                if (liveCount > 0) {
                    LiquidGlassBadge(
                        text = "$liveCount LIVE",
                        color = ExpenseRose
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LiquidGlassBadge(
                    text = "$matchCount laga",
                    color = if (isCollapsed) cs.onSurfaceVariant else cs.primary
                )
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (isCollapsed) "Bentangkan bagian $title" else "Ciutkan bagian $title",
                    tint = if (isCollapsed) cs.onSurfaceVariant else cs.primary,
                    modifier = Modifier
                        .size(22.dp)
                        .rotate(chevronRotation)
                )
            }
        }
    }
}

@Composable
private fun FootballMatchCard(
    match: FootballMatch,
    showDateBadge: Boolean = false,
    isFollowed: Boolean = false,
    isFavoriteMatch: Boolean = false,
    isStatsExpanded: Boolean = false,
    isLoadingStats: Boolean = false,
    statsRows: List<MatchStatRow>? = null,
    statsError: String? = null,
    onToggleStats: () -> Unit = {},
    onToggleFollow: () -> Unit = {},
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val statusColor = when {
        match.isLive -> ExpenseRose
        match.isFinished -> cs.onSurfaceVariant
        else -> cs.primary
    }
    val statusText = when {
        match.isLive -> "LIVE ${match.statusDetail}"
        match.isFinished -> "FT"
        else -> FootballEngine.formatKickoffLocal(match.kickoffMillis)
    }

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("football_match_${match.id}"),
        tintColor = when {
            match.isLive -> ExpenseRose
            isFavoriteMatch -> WarningAmber.copy(alpha = 0.12f)
            else -> null
        },
        glowBorder = match.isLive || isFavoriteMatch,
        padding = 10.dp,
        onClick = onClick
    ) {
        val readableAmber = ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark)
        if ((showDateBadge && match.kickoffMillis > 0L) || isFavoriteMatch) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isFavoriteMatch) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = "Laga tim favorit",
                        tint = readableAmber,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }
                if (showDateBadge && match.kickoffMillis > 0L) {
                    Text(
                        text = FootballEngine.formatShortDateLocal(match.kickoffMillis),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isFavoriteMatch) readableAmber else cs.onSurfaceVariant,
                        fontWeight = if (isFavoriteMatch) FontWeight.SemiBold else FontWeight.Normal,
                        textAlign = TextAlign.Center
                    )
                } else if (isFavoriteMatch) {
                    Text(
                        text = "Tim Favorit",
                        style = MaterialTheme.typography.labelSmall,
                        color = readableAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Home team
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = match.home.shortName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(6.dp))
                    TeamCrest(match.home, size = 26.dp)
                }

                // Center score / kickoff column
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(68.dp)
                ) {
                    if (match.isLive || match.isFinished) {
                        Text(
                            text = "${match.home.score} - ${match.away.score}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface
                        )
                    } else {
                        Text(
                            text = "VS",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(statusColor.copy(alpha = if (match.isLive) 0.18f else 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            maxLines = 1
                        )
                    }
                }

                // Away team
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Start
                ) {
                    TeamCrest(match.away, size = 26.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = match.away.shortName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            if (!match.isFinished) {
                IconButton(
                    onClick = onToggleFollow,
                    modifier = Modifier.testTag("football_bell_${match.id}")
                ) {
                    Icon(
                        imageVector = if (isFollowed) {
                            Icons.Rounded.NotificationsActive
                        } else {
                            Icons.Rounded.NotificationsNone
                        },
                        contentDescription = if (isFollowed) {
                            "Matikan notifikasi pertandingan"
                        } else {
                            "Aktifkan notifikasi kick-off dan gol"
                        },
                        tint = if (isFollowed) ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark) else cs.onSurfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
        if (match.broadcasts.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            BroadcastChannelsStrip(
                broadcasts = match.broadcasts,
                compact = true,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }

        // Expandable inline detailed match stats (penguasaan bola, tendangan ke gawang, pelanggaran)
        if (match.isLive || match.isFinished) {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.28f))
            val statsChevronRot by animateFloatAsState(
                targetValue = if (isStatsExpanded) 180f else 0f,
                animationSpec = spring(stiffness = 450f, dampingRatio = 0.8f),
                label = "match_card_stats_chevron"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleStats)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("football_stats_toggle_${match.id}"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Leaderboard,
                        contentDescription = null,
                        tint = cs.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (isStatsExpanded) "Sembunyikan Statistik Detail" else "Statistik Detail (Penguasaan, Tembakan, Pelanggaran)",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = cs.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = if (isStatsExpanded) "Tutup statistik detail" else "Buka statistik detail",
                    tint = cs.primary,
                    modifier = Modifier
                        .size(18.dp)
                        .rotate(statsChevronRot)
                )
            }

            AnimatedVisibility(
                visible = isStatsExpanded,
                enter = expandVertically(expandFrom = Alignment.Top) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + fadeOut()
            ) {
                MatchCardQuickStatsPanel(
                    statsRows = statsRows,
                    isLoading = isLoadingStats,
                    error = statsError,
                    onOpenFullDetail = onClick
                )
            }
        }
    }
}

private fun pickStatRow(rows: List<MatchStatRow>, vararg keywords: String): MatchStatRow? {
    return rows.firstOrNull { row ->
        val lbl = row.label.lowercase(Locale.US)
        keywords.any { lbl.contains(it) }
    }
}

@Composable
private fun MatchCardQuickStatsPanel(
    statsRows: List<MatchStatRow>?,
    isLoading: Boolean,
    error: String?,
    onOpenFullDetail: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp, start = 4.dp, end = 4.dp, bottom = 2.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when {
            isLoading -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Memuat statistik pertandingan...",
                        style = MaterialTheme.typography.labelSmall,
                        color = cs.onSurfaceVariant
                    )
                }
            }
            error != null -> {
                Text(
                    text = "Statistik belum dapat dimuat: $error",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
            statsRows.isNullOrEmpty() -> {
                Text(
                    text = "Statistik detail belum tersedia dari API untuk laga ini.",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp)
                )
            }
            else -> {
                val possession = pickStatRow(statsRows, "penguasaan", "possession")
                val shotsOnTarget = pickStatRow(
                    statsRows,
                    "tendangan ke gawang",
                    "tepat sasaran",
                    "on target",
                    "on goal"
                )
                val fouls = pickStatRow(statsRows, "pelanggaran", "foul")
                val highlighted = listOfNotNull(
                    possession?.copy(label = "Penguasaan Bola"),
                    shotsOnTarget?.copy(label = "Tendangan ke Gawang"),
                    fouls?.copy(label = "Pelanggaran")
                )
                val displayRows = if (highlighted.isNotEmpty()) highlighted else statsRows.take(3)
                displayRows.forEach { stat ->
                    MatchCardStatBarRow(stat)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(
                onClick = onOpenFullDetail,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Text(
                    text = "Lihat Detail Lengkap",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
private fun MatchCardStatBarRow(stat: MatchStatRow) {
    val cs = MaterialTheme.colorScheme
    val homeFrac = stat.homeFraction.coerceIn(0f, 1f)
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stat.homeValue,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = cs.primary
            )
            Text(
                text = stat.label,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = stat.awayValue,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = cs.secondary
            )
        }
        LinearProgressIndicator(
            progress = { homeFrac },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(4.dp)),
            color = cs.primary,
            trackColor = cs.secondary.copy(alpha = 0.28f)
        )
    }
}

@Composable
private fun TeamCrest(team: FootballTeam, size: Dp) {
    val cs = MaterialTheme.colorScheme
    val logo by produceState<ImageBitmap?>(initialValue = null, key1 = team.logoUrl) {
        value = FootballEngine.loadTeamLogo(team.logoUrl)
    }
    val innerPad = (size * 0.14f).coerceAtLeast(2.dp)
    val bg = remember(team.colorHex) {
        runCatching { Color(android.graphics.Color.parseColor("#${team.colorHex.removePrefix("#")}")) }
            .getOrDefault(Color(0xFF475569))
    }
    val fallbackTextSize = when {
        size <= 22.dp -> 7.5.sp
        size <= 28.dp -> 8.5.sp
        size <= 36.dp -> 9.5.sp
        else -> 11.sp
    }
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (logo != null) Color.White.copy(alpha = 0.95f) else bg.copy(alpha = 0.88f))
            .border(
                width = 0.75.dp,
                color = if (logo != null) cs.outlineVariant.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.22f),
                shape = CircleShape
            )
            .padding(if (logo != null) innerPad else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        if (logo != null) {
            Image(
                bitmap = logo!!,
                contentDescription = "Logo ${team.name}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = team.abbreviation.take(if (size <= 24.dp) 2 else 3),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = fallbackTextSize),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun FootballStatusCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onRetry: (() -> Unit)?
) {
    val cs = MaterialTheme.colorScheme
    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 24.dp) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(cs.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = cs.primary, modifier = Modifier.size(26.dp))
            }
            Text(title, style = MaterialTheme.typography.titleMedium, color = cs.onSurface, textAlign = TextAlign.Center)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
            if (onRetry != null) {
                Spacer(Modifier.height(4.dp))
                Button(onClick = onRetry) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Muat Ulang")
                }
            }
        }
    }
}

@Composable
private fun MatchDetailDialog(
    match: FootballMatch,
    detail: FootballMatchDetail?,
    isLoading: Boolean,
    error: String?,
    isFollowed: Boolean,
    isHomeFavorite: Boolean = false,
    isAwayFavorite: Boolean = false,
    onToggleHomeFavorite: () -> Unit = {},
    onToggleAwayFavorite: () -> Unit = {},
    onToggleFollow: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var tab by remember { mutableIntStateOf(0) } // 0 Ringkasan, 1 Susunan, 2 Statistik

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 20.dp),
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
                // Header scoreboard
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = match.leagueName,
                            style = MaterialTheme.typography.labelMedium,
                            color = cs.primary,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        val dialogContext = LocalContext.current
                        IconButton(
                            onClick = {
                                GoogleFootballSync.openInBrowser(
                                    dialogContext,
                                    GoogleFootballSync.buildMatchGoogleUrl(match)
                                )
                            },
                            modifier = Modifier.testTag("match_detail_google_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = "Cek pertandingan di Google",
                                tint = cs.primary
                            )
                        }
                        if (!match.isFinished) {
                            IconButton(
                                onClick = onToggleFollow,
                                modifier = Modifier.testTag("match_detail_bell_btn")
                            ) {
                                Icon(
                                    imageVector = if (isFollowed) {
                                        Icons.Rounded.NotificationsActive
                                    } else {
                                        Icons.Rounded.NotificationsNone
                                    },
                                    contentDescription = if (isFollowed) {
                                        "Matikan notifikasi pertandingan"
                                    } else {
                                        "Aktifkan notifikasi kick-off dan gol"
                                    },
                                    tint = if (isFollowed) ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark) else cs.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("match_detail_close_btn")
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Tutup",
                                tint = cs.onSurface
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            TeamCrest(match.home, size = 40.dp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                match.home.shortName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            IconButton(
                                onClick = onToggleHomeFavorite,
                                modifier = Modifier.testTag("match_detail_fav_home_btn")
                            ) {
                                Icon(
                                    imageVector = if (isHomeFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = if (isHomeFavorite) "Hapus ${match.home.shortName} dari favorit" else "Favoritkan ${match.home.shortName}",
                                    tint = if (isHomeFavorite) ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark) else cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (match.isLive || match.isFinished) "${match.home.score} - ${match.away.score}" else "VS",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (match.isLive) "LIVE ${match.statusDetail}" else if (match.isFinished) "FT" else FootballEngine.formatKickoffLocal(match.kickoffMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (match.isLive) ExpenseRose else cs.onSurfaceVariant,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            TeamCrest(match.away, size = 40.dp)
                            Spacer(Modifier.height(4.dp))
                            Text(
                                match.away.shortName,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center
                            )
                            IconButton(
                                onClick = onToggleAwayFavorite,
                                modifier = Modifier.testTag("match_detail_fav_away_btn")
                            ) {
                                Icon(
                                    imageVector = if (isAwayFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = if (isAwayFavorite) "Hapus ${match.away.shortName} dari favorit" else "Favoritkan ${match.away.shortName}",
                                    tint = if (isAwayFavorite) ensureReadableAccent(WarningAmber, LocalLiquidGlassConfig.current.isDark) else cs.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 4 Compact FotMob-style Tabs: Ringkasan, Susunan, H2H, Statistik
                val detailTabs = listOf(
                    "Ringkasan" to "match_tab_summary",
                    "Susunan" to "match_tab_lineup",
                    "H2H" to "match_tab_h2h",
                    "Statistik" to "match_tab_stats"
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(cs.onSurface.copy(alpha = 0.06f))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    detailTabs.forEachIndexed { idx, (label, tag) ->
                        val selected = tab == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(11.dp))
                                .background(if (selected) cs.primary else Color.Transparent)
                                .clickable { tab = idx }
                                .padding(horizontal = 4.dp, vertical = 7.dp)
                                .testTag(tag),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.5.sp),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Scrollable body
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when {
                        isLoading -> {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 2.5.dp)
                            }
                        }
                        error != null -> {
                            Text(
                                text = "Detail belum bisa dimuat: $error",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        detail != null && tab == 0 -> {
                            // Ultra-compact Summary card: info + TV broadcast + key events + H2H quick link
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(cs.onSurface.copy(alpha = 0.045f))
                                    .border(0.75.dp, cs.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        Icons.Rounded.Stadium,
                                        contentDescription = null,
                                        tint = cs.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = buildString {
                                            append(FootballEngine.formatShortDateLocal(match.kickoffMillis))
                                            append(" • ")
                                            append(FootballEngine.formatKickoffLocal(match.kickoffMillis))
                                            if (detail.venue.isNotBlank()) append(" • ${detail.venue}")
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                        color = cs.onSurface,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                val subMeta = buildString {
                                    if (detail.referee.isNotBlank()) append("Wasit: ${detail.referee}")
                                    if (detail.attendance.isNotBlank()) {
                                        if (isNotEmpty()) append(" • ")
                                        append(detail.attendance)
                                    }
                                }
                                if (subMeta.isNotBlank()) {
                                    Text(
                                        text = subMeta,
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                        color = cs.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(start = 20.dp)
                                    )
                                }
                            }

                            // Compact TV & Streaming channels strip
                            if (detail.broadcasts.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Siaran:",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        color = cs.onSurfaceVariant,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    BroadcastChannelsStrip(
                                        broadcasts = detail.broadcasts,
                                        compact = false,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }

                            // Compact H2H quick preview pill (jumps to H2H tab)
                            detail.h2h?.takeIf { it.totalMatches > 0 }?.let { h ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(cs.primary.copy(alpha = 0.08f))
                                        .clickable { tab = 2 }
                                        .padding(horizontal = 10.dp, vertical = 6.dp)
                                        .testTag("match_summary_h2h_jump"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "H2H (${h.totalMatches} laga): ${match.home.abbreviation} ${h.homeWins} • Seri ${h.draws} • ${match.away.abbreviation} ${h.awayWins}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
                                        fontWeight = FontWeight.SemiBold,
                                        color = cs.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = "Lihat detail H2H",
                                        tint = cs.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))

                            if (detail.events.isEmpty()) {
                                Text(
                                    text = "Belum ada kejadian kunci untuk laga ini.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 4.dp)
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    detail.events.forEach { ev -> MatchEventLine(ev) }
                                }
                            }
                        }
                        detail != null && tab == 1 -> {
                            MatchLineupSection(
                                homeLineup = detail.homeLineup,
                                awayLineup = detail.awayLineup,
                                isFinished = match.isFinished,
                                isLive = match.isLive
                            )
                        }
                        detail != null && tab == 2 -> {
                            MatchHeadToHeadSection(
                                match = match,
                                h2h = detail.h2h
                            )
                        }
                        detail != null && tab == 3 -> {
                            if (detail.stats.isEmpty()) {
                                Text(
                                    text = "Statistik pertandingan belum tersedia.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = cs.onSurfaceVariant
                                )
                            } else {
                                detail.stats.forEach { stat -> MatchStatBar(stat) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchEventLine(ev: MatchKeyEvent) {
    val cs = MaterialTheme.colorScheme
    val badgeColor = when (ev.type) {
        "goal" -> IncomeEmerald
        "yellow" -> WarningAmber
        "red" -> ExpenseRose
        else -> cs.secondary
    }
    val badgeLabel = when (ev.type) {
        "goal" -> "GOL"
        "yellow" -> "KK"
        "red" -> "KM"
        "sub" -> "SUB"
        else -> "INF"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = ev.minute,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            fontWeight = FontWeight.Bold,
            color = cs.primary,
            modifier = Modifier.width(32.dp),
            maxLines = 1
        )
        Box(
            modifier = Modifier
                .width(32.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(badgeColor.copy(alpha = 0.16f))
                .padding(horizontal = 4.dp, vertical = 1.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                badgeLabel,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                fontWeight = FontWeight.Bold,
                color = badgeColor,
                maxLines = 1
            )
        }
        Text(
            text = ev.description,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp, lineHeight = 14.5.sp),
            color = cs.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun MatchStatBar(stat: MatchStatRow) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(stat.homeValue, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.primary)
            Text(stat.label, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            Text(stat.awayValue, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = cs.secondary)
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(cs.onSurface.copy(alpha = 0.08f))
        ) {
            val hWeight = stat.homeFraction.coerceIn(0.05f, 0.95f)
            Box(
                modifier = Modifier
                    .weight(hWeight)
                    .fillMaxSize()
                    .background(cs.primary)
            )
            Box(
                modifier = Modifier
                    .weight(1f - hWeight)
                    .fillMaxSize()
                    .background(cs.secondary.copy(alpha = 0.65f))
            )
        }
    }
}
