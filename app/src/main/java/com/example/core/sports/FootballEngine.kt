package com.example.core.sports

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference

data class FootballLeague(
    val slug: String,
    val name: String,
    val shortName: String
)

data class FootballTeam(
    val id: String,
    val name: String,
    val shortName: String,
    val abbreviation: String,
    val logoUrl: String,
    val score: String,
    val colorHex: String
)

data class BroadcastChannel(
    val name: String,
    val type: String, // "TV", "Streaming", "Global"
    val isIndonesian: Boolean = true
)

data class H2HMatchItem(
    val id: String,
    val dateMillis: Long,
    val competition: String,
    val homeName: String,
    val awayName: String,
    val homeScore: Int,
    val awayScore: Int,
    val winnerSide: Int // 1 = current match's home team won, -1 = away team won, 0 = draw
)

data class TeamRecentMatch(
    val dateMillis: Long,
    val opponent: String,
    val scoreText: String,
    val result: String, // "W", "D", "L"
    val isHome: Boolean,
    val competition: String
)

data class HeadToHeadData(
    val totalMatches: Int,
    val homeWins: Int,
    val draws: Int,
    val awayWins: Int,
    val homeGoals: Int,
    val awayGoals: Int,
    val homeCleanSheets: Int,
    val awayCleanSheets: Int,
    val headline: String = "",
    val pastMatches: List<H2HMatchItem> = emptyList(),
    val homeForm: List<String> = emptyList(),
    val awayForm: List<String> = emptyList(),
    val homeRecord: String = "",
    val awayRecord: String = "",
    val homeRecentMatches: List<TeamRecentMatch> = emptyList(),
    val awayRecentMatches: List<TeamRecentMatch> = emptyList()
)

data class FootballMatch(
    val id: String,
    val leagueSlug: String,
    val leagueName: String,
    val kickoffMillis: Long,
    val statusState: String, // "pre", "in", "post"
    val statusDetail: String, // e.g., "45'", "HT", "FT", "NS"
    val isLive: Boolean,
    val isFinished: Boolean,
    val venue: String,
    val home: FootballTeam,
    val away: FootballTeam,
    val broadcasts: List<BroadcastChannel> = emptyList()
)

data class MatchKeyEvent(
    val minute: String,
    val type: String, // goal, yellow, red, sub, other
    val description: String,
    val isHome: Boolean?
)

data class MatchStatRow(
    val label: String,
    val homeValue: String,
    val awayValue: String,
    val homeFraction: Float
)

data class LineupPlayer(
    val name: String,
    val shortName: String,
    val jersey: String,
    val positionAbbr: String,
    val positionName: String,
    val isStarter: Boolean,
    val formationPlace: Int,
    val subbedIn: Boolean = false,
    val subbedOut: Boolean = false,
    val goals: Int = 0,
    val assists: Int = 0,
    val saves: Int = 0,
    val shotsOnTarget: Int = 0,
    val yellowCards: Int = 0,
    val redCards: Int = 0,
    val isCaptain: Boolean = false,
    val rating: Double? = null,
    val isMotm: Boolean = false,
    val ratingSummary: String = ""
)

data class TeamLineup(
    val teamId: String,
    val teamName: String,
    val shortName: String,
    val logoUrl: String,
    val colorHex: String,
    val formation: String,
    val starters: List<LineupPlayer>,
    val substitutes: List<LineupPlayer>
)

data class FootballMatchDetail(
    val match: FootballMatch,
    val venue: String,
    val referee: String,
    val attendance: String,
    val events: List<MatchKeyEvent>,
    val stats: List<MatchStatRow>,
    val homeLineup: TeamLineup?,
    val awayLineup: TeamLineup?,
    val broadcasts: List<BroadcastChannel> = match.broadcasts,
    val h2h: HeadToHeadData? = null
)

data class MatchFetchResult(
    val matches: List<FootballMatch>,
    val isFallbackNearest: Boolean = false,
    val note: String = "",
    val syncedAtMillis: Long = System.currentTimeMillis(),
    val sourcesUsed: List<String> = emptyList(),
    val fromCache: Boolean = false
)

data class MatchSyncBundle(
    val all: List<FootballMatch>,
    val finished: List<FootballMatch>,
    val live: List<FootballMatch>,
    val upcoming: List<FootballMatch>,
    val isFallbackNearest: Boolean = false,
    val note: String = "",
    val syncedAtMillis: Long = System.currentTimeMillis(),
    val sourcesUsed: List<String> = emptyList(),
    val fromCache: Boolean = false
)

data class StandingZoneLegend(
    val colorHex: String,
    val label: String
)

data class StandingRow(
    val rank: Int,
    val teamName: String,
    val shortName: String,
    val logoUrl: String,
    val played: Int,
    val wins: Int,
    val draws: Int,
    val losses: Int,
    val goalDiff: Int,
    val points: Int,
    val zoneColorHex: String,
    val teamId: String = "",
    val abbreviation: String = "",
    val goalsFor: Int = 0,
    val goalsAgainst: Int = 0,
    val ppg: Double = if (played > 0) points.toDouble() / played else 0.0,
    val noteDescription: String = "",
    val recentForm: List<String> = emptyList(),
    val streak: String = "",
    val homeRecord: String = "",
    val awayRecord: String = "",
    val isPlayingLive: Boolean = false,
    val liveScoreText: String = "",
    val rankChange: Int = 0
)

data class LeagueStandingsTable(
    val leagueSlug: String,
    val leagueName: String,
    val seasonLabel: String,
    val rows: List<StandingRow>,
    val zones: List<StandingZoneLegend>,
    val liveMatchCount: Int,
    val syncedAtMillis: Long = System.currentTimeMillis(),
    val recentTeamMatches: Map<String, List<TeamRecentMatch>> = emptyMap(),
    val nextTeamMatch: Map<String, FootballMatch> = emptyMap()
)

/**
 * Unified football data engine backed by:
 * - [FootballDataIoClient] (`BuildConfig.FOOTBALLDATA_API_KEY`)
 * - [ApiNinjasFootballClient] (`BuildConfig.API_NINJAS_API_KEY`)
 * - [HighlightlyFootballClient] (`BuildConfig.HIGHLIGHTLY_API_KEY`)
 * - [TheSportsDbClient] (`BuildConfig.THESPORTSDB_API_KEY`)
 * - [TheSportsDbV1Client] (public free v1 API key `123` — `lookupevent`, `eventsday`, fixtures, standings)
 * - [ApiSportsFootballClient] (`BuildConfig.API_SPORTS_FOOTBALL_KEY` — API-Football v3)
 */
object FootballEngine {

    const val ALL_LEAGUES_SLUG = "all"

    val LEAGUES: List<FootballLeague> = listOf(
        FootballLeague(ALL_LEAGUES_SLUG, "Semua Liga Top", "Semua"),
        FootballLeague("uefa.champions", "UEFA Champions League", "UCL"),
        FootballLeague("eng.1", "Premier League", "EPL"),
        FootballLeague("esp.1", "LaLiga", "LaLiga"),
        FootballLeague("ita.1", "Serie A", "Serie A"),
        FootballLeague("ger.1", "Bundesliga", "Bundesliga"),
        FootballLeague("fra.1", "Ligue 1", "Ligue 1"),
        FootballLeague("uefa.europa", "UEFA Europa League", "UEL"),
        FootballLeague("uefa.europa.conf", "Conference League", "UECL"),
        FootballLeague("ned.1", "Eredivisie", "Eredivisie"),
        FootballLeague("por.1", "Primeira Liga", "Portugal"),
        FootballLeague("idn.1", "Liga 1 Indonesia", "Liga 1 ID"),
        FootballLeague("usa.1", "MLS", "MLS")
    )

    private val LEAGUE_RANK_MAP: Map<String, Int> = LEAGUES
        .filter { it.slug != ALL_LEAGUES_SLUG }
        .mapIndexed { index, league -> league.slug to index }
        .toMap()

    fun leagueRank(slug: String): Int = LEAGUE_RANK_MAP[slug] ?: 999

    private val logoCache = object : LruCache<String, ImageBitmap>(120) {}
    private const val CACHE_TTL_IDLE_MS = 5 * 60_000L
    private const val CACHE_TTL_LIVE_MS = 75_000L

    private val syncCache = ConcurrentHashMap<String, MatchSyncBundle>()
    private val dateCache = ConcurrentHashMap<String, MatchFetchResult>()

    // Leagues NOT covered by FootballData.io bulk endpoints, prioritized in API-Ninjas multi-league sync
    private val NON_FD_API_NINJAS_LEAGUES = listOf(
        "seriea", "bundesliga", "ligue1", "uecl", "eredivisie", "primeiraliga", "mls"
    )

    private val _masterApiEnabled = MutableStateFlow(false)
    val masterApiEnabledFlow: StateFlow<Boolean> = _masterApiEnabled.asStateFlow()

    @Volatile
    var masterApiEnabled: Boolean = false
        private set

    fun setMasterApiEnabled(enabled: Boolean) {
        val changed = masterApiEnabled != enabled
        masterApiEnabled = enabled
        _masterApiEnabled.value = enabled
        if (changed && !enabled) {
            invalidateScheduleCache()
        }
    }

    @Volatile
    var footballDataEnabled: Boolean = true
        private set

    @Volatile
    var highlightlyEnabled: Boolean = true
        private set

    @Volatile
    var apiNinjasEnabled: Boolean = true
        private set

    @Volatile
    var theSportsDbEnabled: Boolean = true
        private set

    @Volatile
    var theSportsDbV1Enabled: Boolean = true
        private set

    @Volatile
    var apiSportsEnabled: Boolean = true
        private set

    private val fdActive: Boolean
        get() = masterApiEnabled && footballDataEnabled && FootballDataIoClient.isConfigured

    private val hlActive: Boolean
        get() = masterApiEnabled && highlightlyEnabled && HighlightlyFootballClient.isConfigured

    private val anActive: Boolean
        get() = masterApiEnabled && apiNinjasEnabled && ApiNinjasFootballClient.isConfigured

    private val tsdbActive: Boolean
        get() = masterApiEnabled && theSportsDbEnabled && TheSportsDbClient.isConfigured

    private val tsdb1Active: Boolean
        get() = masterApiEnabled && theSportsDbV1Enabled && TheSportsDbV1Client.isConfigured

    private val asActive: Boolean
        get() = masterApiEnabled && apiSportsEnabled && ApiSportsFootballClient.isConfigured

    fun updateApiToggles(
        fd: Boolean,
        hl: Boolean,
        an: Boolean,
        tsdb: Boolean = theSportsDbEnabled,
        tsdb1: Boolean = theSportsDbV1Enabled,
        apiSports: Boolean = apiSportsEnabled
    ) {
        val changed = footballDataEnabled != fd ||
            highlightlyEnabled != hl ||
            apiNinjasEnabled != an ||
            theSportsDbEnabled != tsdb ||
            theSportsDbV1Enabled != tsdb1 ||
            apiSportsEnabled != apiSports
        footballDataEnabled = fd
        highlightlyEnabled = hl
        apiNinjasEnabled = an
        theSportsDbEnabled = tsdb
        theSportsDbV1Enabled = tsdb1
        apiSportsEnabled = apiSports
        if (changed) {
            invalidateScheduleCache()
        }
    }

    fun invalidateScheduleCache() {
        syncCache.clear()
        dateCache.clear()
    }

    val activeApiCodes: List<String>
        get() = buildList {
            if (fdActive) add("FD")
            if (hlActive) add("HL")
            if (anActive) add("AN")
            if (tsdbActive) add("TSDB")
            if (tsdb1Active) add("TSDB1")
            if (asActive) add("AS")
        }

    val hasAnyConfiguredApi: Boolean
        get() = masterApiEnabled && (fdActive || anActive || hlActive || tsdbActive || tsdb1Active || asActive)

    private fun requireConfiguredApi() {
        if (!masterApiEnabled) {
            throw IllegalStateException(
                "API jadwal bola sedang nonaktif. Aktifkan di Pengaturan → Sepak Bola untuk memuat skor & jadwal."
            )
        }
        val anyKeyPresent = FootballDataIoClient.isConfigured ||
            ApiNinjasFootballClient.isConfigured ||
            HighlightlyFootballClient.isConfigured ||
            TheSportsDbClient.isConfigured ||
            TheSportsDbV1Client.isConfigured ||
            ApiSportsFootballClient.isConfigured
        if (!anyKeyPresent) {
            throw IllegalStateException(
                "API sepak bola belum aktif. Tambahkan FOOTBALLDATA_API_KEY, API_NINJAS_API_KEY, HIGHLIGHTLY_API_KEY, THESPORTSDB_API_KEY, atau API_SPORTS_FOOTBALL_KEY di panel Secrets AI Studio."
            )
        }
        if (!hasAnyConfiguredApi) {
            throw IllegalStateException(
                "Semua API sepak bola sedang dimatikan. Aktifkan kembali API Jadwal Bola di menu Pengaturan."
            )
        }
    }

    fun formatDateParam(millis: Long): String {
        val fmt = SimpleDateFormat("yyyyMMdd", Locale.US)
        return fmt.format(Date(millis))
    }

    fun formatKickoffLocal(millis: Long): String {
        if (millis <= 0L) return "--:--"
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        return fmt.format(Date(millis))
    }

    fun formatShortDateLocal(millis: Long): String {
        if (millis <= 0L) return ""
        val fmt = SimpleDateFormat("EEE, d MMM", Locale.forLanguageTag("id-ID"))
        return fmt.format(Date(millis))
    }

    fun formatFullDateLocal(millis: Long): String {
        if (millis <= 0L) return "-"
        val fmt = SimpleDateFormat("EEE, d MMM yyyy • HH:mm", Locale.forLanguageTag("id-ID"))
        return fmt.format(Date(millis))
    }

    private fun utcDateIsoOffset(dayOffset: Int): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
        }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(cal.time)
    }

    private fun localStartOfDayMillis(dayOffset: Int): Long {
        return Calendar.getInstance().apply {
            add(Calendar.DAY_OF_YEAR, dayOffset)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun isSameLocalDay(millis: Long, targetDayOffset: Int): Boolean {
        if (millis <= 0L) return false
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 12)
            add(Calendar.DAY_OF_YEAR, targetDayOffset)
        }
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return cal.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            cal.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
    }

    private fun normalizeTeamKey(raw: String): String {
        return raw.lowercase(Locale.US)
            .replace(Regex("\\b(fc|cf|afc|sc|ac|cd|ud|rcd|sd|fk|sk|club|de|la|el|the)\\b"), " ")
            .replace(Regex("[^a-z0-9]"), "")
            .take(10)
    }

    private fun enrichMatch(primary: FootballMatch, secondary: FootballMatch): FootballMatch {
        val mergedSlug = if (
            primary.leagueSlug == ALL_LEAGUES_SLUG ||
            primary.leagueSlug.startsWith("fd.") ||
            primary.leagueSlug.startsWith("hl.") ||
            primary.leagueSlug.startsWith("tsdb.") ||
            primary.leagueSlug.startsWith("tsdb1.") ||
            primary.leagueSlug.startsWith("as.")
        ) {
            secondary.leagueSlug.takeIf {
                it != ALL_LEAGUES_SLUG &&
                    !it.startsWith("fd.") &&
                    !it.startsWith("hl.") &&
                    !it.startsWith("tsdb.") &&
                    !it.startsWith("tsdb1.") &&
                    !it.startsWith("as.")
            } ?: primary.leagueSlug
        } else {
            primary.leagueSlug
        }
        val mergedHomeScore = if (primary.home.score == "-" || primary.home.score.isBlank()) secondary.home.score else primary.home.score
        val mergedAwayScore = if (primary.away.score == "-" || primary.away.score.isBlank()) secondary.away.score else primary.away.score
        return primary.copy(
            leagueSlug = mergedSlug,
            venue = primary.venue.ifBlank { secondary.venue },
            home = primary.home.copy(
                logoUrl = primary.home.logoUrl.ifBlank { secondary.home.logoUrl },
                score = mergedHomeScore,
                shortName = if (
                    primary.home.shortName == primary.home.name &&
                    secondary.home.shortName.isNotBlank() &&
                    secondary.home.shortName.length < primary.home.shortName.length
                ) secondary.home.shortName else primary.home.shortName
            ),
            away = primary.away.copy(
                logoUrl = primary.away.logoUrl.ifBlank { secondary.away.logoUrl },
                score = mergedAwayScore,
                shortName = if (
                    primary.away.shortName == primary.away.name &&
                    secondary.away.shortName.isNotBlank() &&
                    secondary.away.shortName.length < primary.away.shortName.length
                ) secondary.away.shortName else primary.away.shortName
            ),
            broadcasts = primary.broadcasts.ifEmpty { secondary.broadcasts }
        )
    }

    private fun matchPriorityScore(m: FootballMatch): Int {
        var score = 0
        if (m.isLive) score += 100
        if (m.isFinished) score += 40
        if (m.home.score != "-" && m.home.score.isNotBlank()) score += 20
        if (m.home.logoUrl.isNotBlank() || m.away.logoUrl.isNotBlank()) score += 15
        if (m.id.startsWith(FootballDataIoClient.ID_PREFIX)) score += 10
        else if (m.id.startsWith(HighlightlyFootballClient.ID_PREFIX)) score += 8
        else if (m.id.startsWith(ApiSportsFootballClient.ID_PREFIX)) score += 9
        else if (m.id.startsWith(TheSportsDbClient.ID_PREFIX)) score += 6
        else if (m.id.startsWith(TheSportsDbV1Client.ID_PREFIX)) score += 5
        if (m.venue.isNotBlank()) score += 3
        if (
            m.leagueSlug != ALL_LEAGUES_SLUG &&
            !m.leagueSlug.startsWith("fd.") &&
            !m.leagueSlug.startsWith("hl.") &&
            !m.leagueSlug.startsWith("tsdb.") &&
            !m.leagueSlug.startsWith("tsdb1.") &&
            !m.leagueSlug.startsWith("as.")
        ) score += 5
        return score
    }

    private fun sortMatches(list: List<FootballMatch>): List<FootballMatch> {
        val byId = LinkedHashMap<String, FootballMatch>(list.size)
        for (match in list) {
            val key = if (match.id.isNotBlank()) match.id else "${match.leagueSlug}_${match.kickoffMillis}"
            val existing = byId[key]
            if (existing == null) {
                byId[key] = match
            } else if (matchPriorityScore(match) >= matchPriorityScore(existing)) {
                byId[key] = enrichMatch(match, existing)
            } else {
                byId[key] = enrichMatch(existing, match)
            }
        }
        // Cross-provider deduplication (same kickoff within 30m + matching team names).
        // Merges missing logos, venues, scores, and live minutes across FD, HL, and AN.
        val byFixture = LinkedHashMap<String, FootballMatch>(byId.size)
        for (match in byId.values) {
            val fixtureKey = if (match.kickoffMillis > 0L) {
                val bucket = match.kickoffMillis / (30 * 60_000L)
                "${bucket}_${normalizeTeamKey(match.home.name)}_${normalizeTeamKey(match.away.name)}"
            } else {
                match.id
            }
            val existing = byFixture[fixtureKey]
            if (existing == null) {
                byFixture[fixtureKey] = match
            } else if (matchPriorityScore(match) > matchPriorityScore(existing)) {
                byFixture[fixtureKey] = enrichMatch(match, existing)
            } else {
                byFixture[fixtureKey] = enrichMatch(existing, match)
            }
        }
        return byFixture.values
            .sortedWith(
                compareBy<FootballMatch> {
                    when {
                        it.isLive -> 0
                        !it.isFinished -> 1
                        else -> 2
                    }
                }.thenBy { it.kickoffMillis }
            )
    }

    private fun buildSyncBundle(
        matches: List<FootballMatch>,
        sourcesUsed: List<String>,
        fromCache: Boolean = false
    ): MatchSyncBundle {
        val combined = sortMatches(matches)
        return MatchSyncBundle(
            all = combined,
            finished = combined.filter { it.isFinished }.sortedByDescending { it.kickoffMillis },
            live = combined.filter { it.isLive }.sortedBy { it.kickoffMillis },
            upcoming = combined.filter { !it.isLive && !it.isFinished }.sortedBy { it.kickoffMillis },
            isFallbackNearest = false,
            note = "",
            syncedAtMillis = System.currentTimeMillis(),
            sourcesUsed = sourcesUsed,
            fromCache = fromCache
        )
    }

    private fun isCacheFresh(syncedAtMillis: Long, hasLive: Boolean): Boolean {
        val ttl = if (hasLive) CACHE_TTL_LIVE_MS else CACHE_TTL_IDLE_MS
        return (System.currentTimeMillis() - syncedAtMillis) < ttl
    }

    fun resolveBroadcastChannels(leagueSlug: String, apiNames: List<String>): List<BroadcastChannel> {
        val list = ArrayList<BroadcastChannel>()
        val officialId: List<BroadcastChannel> = when (leagueSlug) {
            "idn.1" -> listOf(
                BroadcastChannel("Indosiar", "TV", isIndonesian = true),
                BroadcastChannel("Vidio", "Streaming", isIndonesian = true)
            )
            "eng.1" -> listOf(
                BroadcastChannel("Vidio", "Streaming", isIndonesian = true),
                BroadcastChannel("SCTV / Moji", "TV", isIndonesian = true)
            )
            "uefa.champions", "uefa.europa", "uefa.europa.conf" -> listOf(
                BroadcastChannel("Vidio", "Streaming", isIndonesian = true),
                BroadcastChannel("SCTV", "TV", isIndonesian = true),
                BroadcastChannel("beIN Sports", "TV", isIndonesian = true)
            )
            "ita.1" -> listOf(BroadcastChannel("Vidio", "Streaming", isIndonesian = true))
            "esp.1" -> listOf(
                BroadcastChannel("beIN Sports", "TV", isIndonesian = true),
                BroadcastChannel("Vidio", "Streaming", isIndonesian = true)
            )
            "ger.1" -> listOf(
                BroadcastChannel("Vision+", "Streaming", isIndonesian = true),
                BroadcastChannel("RCTI / iNews", "TV", isIndonesian = true)
            )
            "fra.1" -> listOf(
                BroadcastChannel("beIN Sports", "TV", isIndonesian = true),
                BroadcastChannel("Vidio", "Streaming", isIndonesian = true)
            )
            "ned.1" -> listOf(BroadcastChannel("Vidio", "Streaming", isIndonesian = true))
            else -> emptyList()
        }
        list.addAll(officialId)

        val existingLower = list.map { it.name.lowercase(Locale.US) }.toHashSet()
        apiNames.take(3).forEach { raw ->
            val clean = raw.trim()
            if (clean.isNotBlank() && existingLower.add(clean.lowercase(Locale.US))) {
                list.add(BroadcastChannel(clean, "Global", isIndonesian = false))
            }
        }
        return list
    }

    private fun localizeZoneLabel(rawDesc: String): String {
        val d = rawDesc.lowercase(Locale.US)
        return when {
            d.contains("champions league") && d.contains("qual") -> "Kualifikasi Liga Champions"
            d.contains("champions league") || d == "ucl" -> "Liga Champions (UCL)"
            d.contains("europa league") || d == "uel" -> "Liga Europa (UEL)"
            d.contains("conference league") || d == "uecl" -> "Conference League (UECL)"
            d.contains("relegation") && d.contains("play") -> "Play-off Degradasi"
            d.contains("relegation") || d == "relegated" -> "Zona Degradasi"
            d.contains("promotion") && d.contains("play") -> "Play-off Promosi"
            d.contains("promotion") -> "Promosi"
            d.contains("playoff") || d.contains("play-off") -> "Play-off"
            rawDesc.isNotBlank() -> rawDesc
            else -> ""
        }
    }

    suspend fun fetchMatchesSmart(
        leagueSlug: String,
        dateParam: String,
        selectedDayOffset: Int,
        forceNearestWeek: Boolean = false,
        forceRefresh: Boolean = false
    ): Result<MatchFetchResult> = withContext(Dispatchers.IO) {
        runCatching {
            requireConfiguredApi()
            val cacheKey = "${leagueSlug}_${dateParam}_$forceNearestWeek"
            if (!forceRefresh) {
                dateCache[cacheKey]?.let { cached ->
                    if (isCacheFresh(cached.syncedAtMillis, cached.matches.any { it.isLive })) {
                        return@runCatching cached.copy(fromCache = true)
                    }
                }
            }

            val lastError = AtomicReference<Throwable?>(null)
            val sourcesUsed = java.util.Collections.synchronizedList(mutableListOf<String>())

            if (!forceNearestWeek) {
                // First reuse fresh full-schedule cache if it already covers this exact local day
                if (!forceRefresh) {
                    syncCache[leagueSlug]?.takeIf { isCacheFresh(it.syncedAtMillis, it.live.isNotEmpty()) }?.let { cachedBundle ->
                        val fromSync = sortMatches(cachedBundle.all.filter { isSameLocalDay(it.kickoffMillis, selectedDayOffset) })
                        if (fromSync.isNotEmpty()) {
                            val result = MatchFetchResult(
                                matches = fromSync,
                                isFallbackNearest = false,
                                syncedAtMillis = cachedBundle.syncedAtMillis,
                                sourcesUsed = cachedBundle.sourcesUsed,
                                fromCache = true
                            )
                            dateCache[cacheKey] = result
                            return@runCatching result
                        }
                    }
                }

                val dateIso = utcDateIsoOffset(selectedDayOffset)
                val fetched = coroutineScope {
                    val fdDef = async {
                        if (!fdActive) {
                            emptyList()
                        } else if (leagueSlug == ALL_LEAGUES_SLUG || FootballDataIoClient.SLUG_TO_LEAGUE_ID.containsKey(leagueSlug)) {
                            val res = when {
                                selectedDayOffset > 0 -> FootballDataIoClient.fetchUpcomingMatches()
                                selectedDayOffset < 0 -> FootballDataIoClient.fetchRecentResults()
                                else -> coroutineScope {
                                    val live = async { FootballDataIoClient.fetchLiveMatches() }
                                    val today = async { FootballDataIoClient.fetchTodayMatches() }
                                    val lRes = live.await()
                                    val tRes = today.await()
                                    if (lRes.isFailure && tRes.isFailure) {
                                        lastError.compareAndSet(null, lRes.exceptionOrNull() ?: tRes.exceptionOrNull())
                                    }
                                    Result.success(lRes.getOrDefault(emptyList()) + tRes.getOrDefault(emptyList()))
                                }
                            }
                            if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                            val list = res.getOrDefault(emptyList())
                            val filtered = if (leagueSlug == ALL_LEAGUES_SLUG) list else list.filter { it.leagueSlug == leagueSlug }
                            if (filtered.isNotEmpty()) sourcesUsed.add("FD")
                            filtered
                        } else {
                            emptyList()
                        }
                    }
                    val hlDef = async {
                        if (!hlActive) {
                            emptyList()
                        } else if (leagueSlug == ALL_LEAGUES_SLUG || HighlightlyFootballClient.SLUG_TO_QUERY.containsKey(leagueSlug)) {
                            val res = HighlightlyFootballClient.fetchMatchesByDate(leagueSlug, dateIso)
                            if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                            val list = res.getOrDefault(emptyList())
                            if (list.isNotEmpty()) sourcesUsed.add("HL")
                            list
                        } else {
                            emptyList()
                        }
                    }
                    val anDef = async {
                        if (!anActive) {
                            emptyList()
                        } else if (leagueSlug == ALL_LEAGUES_SLUG || ApiNinjasFootballClient.SLUG_TO_LEAGUE.containsKey(leagueSlug)) {
                            val targetLeagues = if (leagueSlug == ALL_LEAGUES_SLUG && fdActive) {
                                NON_FD_API_NINJAS_LEAGUES
                            } else null
                            val res = ApiNinjasFootballClient.fetchMatches(
                                leagueSlug = leagueSlug,
                                dateIso = dateIso,
                                onlyLeagues = targetLeagues
                            )
                            if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                            val list = res.getOrDefault(emptyList())
                            if (list.isNotEmpty()) sourcesUsed.add("AN")
                            list
                        } else {
                            emptyList()
                        }
                    }
                    val tsdbDef = async {
                        if (!tsdbActive || selectedDayOffset != 0) {
                            emptyList()
                        } else {
                            val res = TheSportsDbClient.fetchLiveMatches(leagueSlug)
                            if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                            val list = res.getOrDefault(emptyList())
                            if (list.isNotEmpty()) sourcesUsed.add("TSDB")
                            list
                        }
                    }
                    val tsdb1Def = async {
                        if (!tsdb1Active) {
                            emptyList()
                        } else if (leagueSlug == ALL_LEAGUES_SLUG || TheSportsDbV1Client.SLUG_TO_LEAGUE_ID.containsKey(leagueSlug)) {
                            val res = TheSportsDbV1Client.fetchMatchesByDate(leagueSlug, dateIso)
                            if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                            val list = res.getOrDefault(emptyList())
                            if (list.isNotEmpty()) sourcesUsed.add("TSDB1")
                            list
                        } else {
                            emptyList()
                        }
                    }
                    val asDef = async {
                        if (!asActive) {
                            emptyList()
                        } else if (leagueSlug == ALL_LEAGUES_SLUG || ApiSportsFootballClient.SLUG_TO_LEAGUE_ID.containsKey(leagueSlug)) {
                            val res = ApiSportsFootballClient.fetchMatchesByDate(leagueSlug, dateIso)
                            if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                            val list = res.getOrDefault(emptyList())
                            if (list.isNotEmpty()) sourcesUsed.add("AS")
                            list
                        } else {
                            emptyList()
                        }
                    }
                    fdDef.await() + hlDef.await() + anDef.await() + tsdbDef.await() + tsdb1Def.await() + asDef.await()
                }

                val merged = fetched
                val exactLocalDay = sortMatches(merged.filter { isSameLocalDay(it.kickoffMillis, selectedDayOffset) })
                if (exactLocalDay.isNotEmpty()) {
                    val result = MatchFetchResult(
                        matches = exactLocalDay,
                        isFallbackNearest = false,
                        syncedAtMillis = System.currentTimeMillis(),
                        sourcesUsed = sourcesUsed.distinct().sorted()
                    )
                    dateCache[cacheKey] = result
                    return@runCatching result
                }

                // Fallback to nearest upcoming/recent matches if exact date has no fixtures
                val targetStartMs = localStartOfDayMillis(selectedDayOffset)
                val dayLabel = when (selectedDayOffset) {
                    -1 -> "kemarin"
                    0 -> "hari ini"
                    1 -> "besok"
                    else -> formatShortDateLocal(targetStartMs)
                }
                if (selectedDayOffset >= 0 && merged.isNotEmpty()) {
                    val upcoming = sortMatches(merged.filter { it.isLive || (!it.isFinished && it.kickoffMillis >= targetStartMs) })
                    if (upcoming.isNotEmpty()) {
                        val firstDate = formatShortDateLocal(upcoming.first().kickoffMillis)
                        val result = MatchFetchResult(
                            matches = upcoming,
                            isFallbackNearest = true,
                            note = "Belum ada laga tepat $dayLabel — menampilkan jadwal terdekat mulai $firstDate",
                            syncedAtMillis = System.currentTimeMillis(),
                            sourcesUsed = sourcesUsed.distinct().sorted()
                        )
                        dateCache[cacheKey] = result
                        return@runCatching result
                    }
                }
                val bundle = syncMatchesByStatus(leagueSlug, forceRefresh = false).getOrNull()
                if (bundle != null && bundle.all.isNotEmpty()) {
                    val filtered = if (selectedDayOffset >= 0) {
                        val upcomingAfter = sortMatches(
                            bundle.all.filter { it.isLive || (!it.isFinished && it.kickoffMillis >= targetStartMs) }
                        )
                        val anyUpcoming = sortMatches(bundle.all.filter { it.isLive || !it.isFinished })
                        when {
                            upcomingAfter.isNotEmpty() -> upcomingAfter
                            anyUpcoming.isNotEmpty() -> anyUpcoming
                            else -> bundle.all
                        }
                    } else {
                        bundle.finished.ifEmpty { bundle.all }
                    }
                    val firstUpcomingDate = filtered.firstOrNull { !it.isFinished }?.kickoffMillis?.let { formatShortDateLocal(it) }
                    val noteText = if (!firstUpcomingDate.isNullOrBlank() && selectedDayOffset >= 0) {
                        "Belum ada laga tepat $dayLabel — menampilkan jadwal terdekat mulai $firstUpcomingDate"
                    } else {
                        "Belum ada laga tepat $dayLabel — menampilkan jadwal terdekat yang tersinkron"
                    }
                    val result = MatchFetchResult(
                        matches = filtered,
                        isFallbackNearest = true,
                        note = noteText,
                        syncedAtMillis = bundle.syncedAtMillis,
                        sourcesUsed = (sourcesUsed + bundle.sourcesUsed).distinct().sorted(),
                        fromCache = bundle.fromCache
                    )
                    dateCache[cacheKey] = result
                    return@runCatching result
                }
            } else {
                val bundle = syncMatchesByStatus(leagueSlug, forceRefresh = forceRefresh).getOrThrow()
                if (bundle.all.isNotEmpty()) {
                    val result = MatchFetchResult(
                        matches = bundle.all,
                        isFallbackNearest = true,
                        note = "Menampilkan laga selesai, live & jadwal mendatang terbaru",
                        syncedAtMillis = bundle.syncedAtMillis,
                        sourcesUsed = bundle.sourcesUsed,
                        fromCache = bundle.fromCache
                    )
                    dateCache[cacheKey] = result
                    return@runCatching result
                }
            }

            lastError.get()?.let { throw it }

            MatchFetchResult(
                matches = emptyList(),
                isFallbackNearest = false,
                sourcesUsed = sourcesUsed.distinct().sorted()
            )
        }
    }

    suspend fun fetchMatchDetail(match: FootballMatch): Result<FootballMatchDetail> =
        when {
            match.id.startsWith(FootballDataIoClient.ID_PREFIX) -> FootballDataIoClient.fetchMatchDetail(match)
            match.id.startsWith(ApiNinjasFootballClient.ID_PREFIX) -> ApiNinjasFootballClient.fetchMatchDetail(match)
            match.id.startsWith(HighlightlyFootballClient.ID_PREFIX) -> HighlightlyFootballClient.fetchMatchDetail(match)
            match.id.startsWith(TheSportsDbV1Client.ID_PREFIX) -> TheSportsDbV1Client.fetchMatchDetail(match)
            match.id.startsWith(ApiSportsFootballClient.ID_PREFIX) -> ApiSportsFootballClient.fetchMatchDetail(match)
            else -> Result.success(
                FootballMatchDetail(
                    match = match,
                    venue = match.venue,
                    referee = "",
                    attendance = "",
                    events = emptyList(),
                    stats = emptyList(),
                    homeLineup = null,
                    awayLineup = null,
                    broadcasts = match.broadcasts,
                    h2h = null
                )
            )
        }

    /**
     * Lightweight polling helper for live score updates (~3-5 HTTP requests instead of re-syncing
     * the full multi-day window every 30s). Queries all configured APIs for today/live fixtures
     * and merges updates back into the existing schedule and in-memory cache.
     */
    suspend fun refreshLiveMatches(
        leagueSlug: String,
        existingMatches: List<FootballMatch>
    ): Result<MatchSyncBundle> = withContext(Dispatchers.IO) {
        runCatching {
            requireConfiguredApi()
            val todayIso = utcDateIsoOffset(0)
            val sourcesUsed = java.util.Collections.synchronizedList(mutableListOf<String>())
            val freshUpdates = coroutineScope {
                val fdDef = async {
                    if (!fdActive ||
                        (leagueSlug != ALL_LEAGUES_SLUG && !FootballDataIoClient.SLUG_TO_LEAGUE_ID.containsKey(leagueSlug))
                    ) emptyList()
                    else coroutineScope {
                        val live = async { FootballDataIoClient.fetchLiveMatches().getOrDefault(emptyList()) }
                        val today = async { FootballDataIoClient.fetchTodayMatches().getOrDefault(emptyList()) }
                        val merged = (live.await() + today.await()).let {
                            if (leagueSlug == ALL_LEAGUES_SLUG) it else it.filter { m -> m.leagueSlug == leagueSlug }
                        }
                        if (merged.isNotEmpty()) sourcesUsed.add("FD")
                        merged
                    }
                }
                val hlDef = async {
                    if (!hlActive ||
                        (leagueSlug != ALL_LEAGUES_SLUG && !HighlightlyFootballClient.SLUG_TO_QUERY.containsKey(leagueSlug))
                    ) emptyList()
                    else {
                        val list = HighlightlyFootballClient.fetchMatchesByDate(leagueSlug, todayIso).getOrDefault(emptyList())
                        if (list.isNotEmpty()) sourcesUsed.add("HL")
                        list
                    }
                }
                val anDef = async {
                    if (!anActive ||
                        (leagueSlug != ALL_LEAGUES_SLUG && !ApiNinjasFootballClient.SLUG_TO_LEAGUE.containsKey(leagueSlug))
                    ) emptyList()
                    else {
                        val onlyLeagues = if (leagueSlug == ALL_LEAGUES_SLUG && fdActive) {
                            NON_FD_API_NINJAS_LEAGUES
                        } else null
                        val list = ApiNinjasFootballClient.fetchMatches(
                            leagueSlug = leagueSlug,
                            dateIso = todayIso,
                            status = "in_progress",
                            onlyLeagues = onlyLeagues
                        ).getOrDefault(emptyList())
                        if (list.isNotEmpty()) sourcesUsed.add("AN")
                        list
                    }
                }
                val tsdbDef = async {
                    if (!tsdbActive) emptyList()
                    else {
                        val list = TheSportsDbClient.fetchLiveMatches(leagueSlug).getOrDefault(emptyList())
                        if (list.isNotEmpty()) sourcesUsed.add("TSDB")
                        list
                    }
                }
                val tsdb1Def = async {
                    if (!tsdb1Active ||
                        (leagueSlug != ALL_LEAGUES_SLUG && !TheSportsDbV1Client.SLUG_TO_LEAGUE_ID.containsKey(leagueSlug))
                    ) emptyList()
                    else {
                        val list = TheSportsDbV1Client.fetchMatchesByDate(leagueSlug, todayIso).getOrDefault(emptyList())
                        if (list.isNotEmpty()) sourcesUsed.add("TSDB1")
                        list
                    }
                }
                val asDef = async {
                    if (!asActive ||
                        (leagueSlug != ALL_LEAGUES_SLUG && !ApiSportsFootballClient.SLUG_TO_LEAGUE_ID.containsKey(leagueSlug))
                    ) emptyList()
                    else {
                        val list = ApiSportsFootballClient.fetchLiveMatches(leagueSlug).getOrDefault(emptyList())
                        if (list.isNotEmpty()) sourcesUsed.add("AS")
                        list
                    }
                }
                fdDef.await() + hlDef.await() + anDef.await() + tsdbDef.await() + tsdb1Def.await() + asDef.await()
            }

            val prevSources = syncCache[leagueSlug]?.sourcesUsed.orEmpty()
            val mergedSources = (prevSources + sourcesUsed).distinct().sorted()
            val bundle = buildSyncBundle(existingMatches + freshUpdates, mergedSources, fromCache = false)
            syncCache[leagueSlug] = bundle
            bundle
        }
    }

    /**
     * Efficiently fetches full multi-status schedules across ALL configured APIs in parallel:
     * - FootballData.io (bulk endpoints: live, today, upcoming, results — includes club crests)
     * - Highlightly (all 11 leagues per date in 1 request — includes club crests)
     * - API-Ninjas (fills non-FD leagues on ALL_LEAGUES_SLUG or full date range on single leagues)
     * Results are deduplicated, cross-enriched, and cached in memory with TTL.
     */
    suspend fun syncMatchesByStatus(
        leagueSlug: String,
        windowPastDays: Int = 3,
        windowFutureDays: Int = 7,
        forceRefresh: Boolean = false
    ): Result<MatchSyncBundle> = withContext(Dispatchers.IO) {
        runCatching {
            requireConfiguredApi()
            if (!forceRefresh) {
                syncCache[leagueSlug]?.let { cached ->
                    if (isCacheFresh(cached.syncedAtMillis, cached.live.isNotEmpty())) {
                        return@runCatching cached.copy(fromCache = true)
                    }
                }
            }

            val lastError = AtomicReference<Throwable?>(null)
            val sourcesUsed = java.util.Collections.synchronizedList(mutableListOf<String>())

            val allMerged = coroutineScope {
                val fdDef = async {
                    if (!fdActive) {
                        emptyList()
                    } else if (leagueSlug == ALL_LEAGUES_SLUG || FootballDataIoClient.SLUG_TO_LEAGUE_ID.containsKey(leagueSlug)) {
                        coroutineScope {
                            val liveDef = async { FootballDataIoClient.fetchLiveMatches() }
                            val todayDef = async { FootballDataIoClient.fetchTodayMatches() }
                            val upDef = async { FootballDataIoClient.fetchUpcomingMatches() }
                            val resDef = async { FootballDataIoClient.fetchRecentResults() }
                            val results = listOf(liveDef.await(), todayDef.await(), upDef.await(), resDef.await())
                            results.firstOrNull { it.isFailure }?.exceptionOrNull()?.let { lastError.compareAndSet(null, it) }
                            val merged = results.flatMap { it.getOrDefault(emptyList()) }
                            val filtered = if (leagueSlug == ALL_LEAGUES_SLUG) merged else merged.filter { it.leagueSlug == leagueSlug }
                            if (filtered.isNotEmpty()) sourcesUsed.add("FD")
                            filtered
                        }
                    } else {
                        emptyList()
                    }
                }
                val hlDef = async {
                    if (!hlActive) {
                        emptyList()
                    } else if (leagueSlug == ALL_LEAGUES_SLUG || HighlightlyFootballClient.SLUG_TO_QUERY.containsKey(leagueSlug)) {
                        val offsets = (-windowPastDays.coerceAtMost(1)..windowFutureDays.coerceAtMost(3)).toList()
                        val list = coroutineScope {
                            offsets.map { offset ->
                                async {
                                    val dateIso = utcDateIsoOffset(offset)
                                    val res = HighlightlyFootballClient.fetchMatchesByDate(leagueSlug, dateIso)
                                    if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                                    res.getOrDefault(emptyList())
                                }
                            }.awaitAll().flatten()
                        }
                        if (list.isNotEmpty()) sourcesUsed.add("HL")
                        list
                    } else {
                        emptyList()
                    }
                }
                val anDef = async {
                    if (!anActive) {
                        emptyList()
                    } else if (leagueSlug == ALL_LEAGUES_SLUG || ApiNinjasFootballClient.SLUG_TO_LEAGUE.containsKey(leagueSlug)) {
                        // Efficiency: avoid firing 49 redundant requests for ALL_LEAGUES_SLUG.
                        // Prioritize non-FD leagues on today + tomorrow + yesterday; for a single league, fetch full short window.
                        val offsets = if (leagueSlug == ALL_LEAGUES_SLUG) {
                            listOf(-1, 0, 1)
                        } else {
                            (-windowPastDays.coerceAtMost(2)..windowFutureDays.coerceAtMost(3)).toList()
                        }
                        val onlyLeagues = if (leagueSlug == ALL_LEAGUES_SLUG && fdActive) {
                            NON_FD_API_NINJAS_LEAGUES
                        } else null
                        val list = coroutineScope {
                            offsets.map { offset ->
                                async {
                                    val dateIso = utcDateIsoOffset(offset)
                                    val res = ApiNinjasFootballClient.fetchMatches(
                                        leagueSlug = leagueSlug,
                                        dateIso = dateIso,
                                        onlyLeagues = onlyLeagues
                                    )
                                    if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                                    res.getOrDefault(emptyList())
                                }
                            }.awaitAll().flatten()
                        }
                        if (list.isNotEmpty()) sourcesUsed.add("AN")
                        list
                    } else {
                        emptyList()
                    }
                }
                val tsdbDef = async {
                    if (!tsdbActive) {
                        emptyList()
                    } else {
                        val res = TheSportsDbClient.fetchLiveMatches(leagueSlug)
                        if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                        val list = res.getOrDefault(emptyList())
                        if (list.isNotEmpty()) sourcesUsed.add("TSDB")
                        list
                    }
                }
                val tsdb1Def = async {
                    if (!tsdb1Active) {
                        emptyList()
                    } else if (leagueSlug == ALL_LEAGUES_SLUG) {
                        val offsets = listOf(-1, 0, 1)
                        val list = coroutineScope {
                            offsets.map { offset ->
                                async {
                                    val dateIso = utcDateIsoOffset(offset)
                                    val res = TheSportsDbV1Client.fetchMatchesByDate(leagueSlug, dateIso)
                                    if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                                    res.getOrDefault(emptyList())
                                }
                            }.awaitAll().flatten()
                        }
                        if (list.isNotEmpty()) sourcesUsed.add("TSDB1")
                        list
                    } else if (TheSportsDbV1Client.SLUG_TO_LEAGUE_ID.containsKey(leagueSlug)) {
                        val res = TheSportsDbV1Client.fetchLeagueFixtures(leagueSlug)
                        if (res.isFailure) lastError.compareAndSet(null, res.exceptionOrNull())
                        val list = res.getOrDefault(emptyList())
                        if (list.isNotEmpty()) sourcesUsed.add("TSDB1")
                        list
                    } else {
                        emptyList()
                    }
                }
                val asDef = async {
                    if (!asActive ||
                        (leagueSlug != ALL_LEAGUES_SLUG && !ApiSportsFootballClient.SLUG_TO_LEAGUE_ID.containsKey(leagueSlug))
                    ) {
                        emptyList()
                    } else {
                        coroutineScope {
                            val liveDef = async { ApiSportsFootballClient.fetchLiveMatches(leagueSlug) }
                            val todayDef = async { ApiSportsFootballClient.fetchMatchesByDate(leagueSlug, utcDateIsoOffset(0)) }
                            val lRes = liveDef.await()
                            val tRes = todayDef.await()
                            if (lRes.isFailure && tRes.isFailure) {
                                lastError.compareAndSet(null, lRes.exceptionOrNull() ?: tRes.exceptionOrNull())
                            }
                            val merged = lRes.getOrDefault(emptyList()) + tRes.getOrDefault(emptyList())
                            if (merged.isNotEmpty()) sourcesUsed.add("AS")
                            merged
                        }
                    }
                }
                fdDef.await() + hlDef.await() + anDef.await() + tsdbDef.await() + tsdb1Def.await() + asDef.await()
            }

            val bundle = buildSyncBundle(allMerged, sourcesUsed.distinct().sorted(), fromCache = false)
            if (bundle.all.isEmpty()) {
                lastError.get()?.let { throw it }
            }
            syncCache[leagueSlug] = bundle
            bundle
        }
    }

    suspend fun fetchLeagueStandingsTable(leagueSlug: String): Result<LeagueStandingsTable> =
        withContext(Dispatchers.IO) {
            runCatching {
                requireConfiguredApi()
                val slug = if (leagueSlug == ALL_LEAGUES_SLUG) "eng.1" else leagueSlug

                val (baseTable, leagueMatches) = coroutineScope {
                    val tableDef = async {
                        var lastErr: Throwable? = null
                        if (hlActive && HighlightlyFootballClient.SLUG_TO_QUERY.containsKey(slug)) {
                            val hlRes = HighlightlyFootballClient.fetchLeagueStandings(slug)
                            val hlTable = hlRes.getOrNull()
                            if (hlTable != null && hlTable.rows.isNotEmpty()) {
                                return@async hlTable
                            }
                            lastErr = hlRes.exceptionOrNull()
                        }
                        if (fdActive && FootballDataIoClient.SLUG_TO_LEAGUE_ID.containsKey(slug)) {
                            val fdRes = FootballDataIoClient.fetchLeagueStandings(slug)
                            val fdTable = fdRes.getOrNull()
                            if (fdTable != null && fdTable.rows.isNotEmpty()) {
                                return@async fdTable
                            }
                            lastErr = fdRes.exceptionOrNull()
                        }
                        if (anActive && ApiNinjasFootballClient.SLUG_TO_LEAGUE.containsKey(slug)) {
                            val anRes = ApiNinjasFootballClient.fetchLeagueStandings(slug)
                            val anTable = anRes.getOrNull()
                            if (anTable != null && anTable.rows.isNotEmpty()) {
                                return@async anTable
                            }
                            lastErr = anRes.exceptionOrNull()
                        }
                        if (asActive && ApiSportsFootballClient.SLUG_TO_LEAGUE_ID.containsKey(slug)) {
                            val asRes = ApiSportsFootballClient.fetchLeagueStandings(slug)
                            val asTable = asRes.getOrNull()
                            if (asTable != null && asTable.rows.isNotEmpty()) {
                                return@async asTable
                            }
                            lastErr = asRes.exceptionOrNull()
                        }
                        if (tsdb1Active && TheSportsDbV1Client.SLUG_TO_LEAGUE_ID.containsKey(slug)) {
                            val tsdbRes = TheSportsDbV1Client.fetchLeagueStandings(slug)
                            val tsdbTable = tsdbRes.getOrNull()
                            if (tsdbTable != null && tsdbTable.rows.isNotEmpty()) {
                                return@async tsdbTable
                            }
                            lastErr = tsdbRes.exceptionOrNull()
                        }
                        throw lastErr ?: IllegalStateException("Klasemen liga ini belum tersedia pada API yang aktif.")
                    }
                    val matchesDef = async {
                        runCatching {
                            syncMatchesByStatus(
                                leagueSlug = slug,
                                windowPastDays = 2,
                                windowFutureDays = 4,
                                forceRefresh = false
                            ).getOrNull()?.all.orEmpty()
                        }.getOrDefault(emptyList())
                    }
                    tableDef.await() to matchesDef.await()
                }

                // Enrich standings with live flags, recent matches, next fixture, and localized zone colors
                val liveByKey = HashMap<String, String>()
                val nextByTeamKey = HashMap<String, FootballMatch>()
                val recentByTeamKey = HashMap<String, MutableList<TeamRecentMatch>>()

                val finishedRecent = leagueMatches.filter { it.isFinished }.sortedByDescending { it.kickoffMillis }
                val upcomingSorted = leagueMatches.filter { !it.isFinished && !it.isLive }.sortedBy { it.kickoffMillis }
                val liveNow = leagueMatches.filter { it.isLive }

                liveNow.forEach { m ->
                    val tag = m.statusDetail.ifBlank { "LIVE" }
                    val text = "${m.home.score}-${m.away.score} ($tag)"
                    liveByKey[normalizeTeamKey(m.home.name)] = text
                    liveByKey[normalizeTeamKey(m.away.name)] = text
                }
                upcomingSorted.forEach { m ->
                    val hKey = normalizeTeamKey(m.home.name)
                    val aKey = normalizeTeamKey(m.away.name)
                    if (!nextByTeamKey.containsKey(hKey)) nextByTeamKey[hKey] = m
                    if (!nextByTeamKey.containsKey(aKey)) nextByTeamKey[aKey] = m
                }
                finishedRecent.forEach { m ->
                    val hScore = m.home.score.toIntOrNull()
                    val aScore = m.away.score.toIntOrNull()
                    if (hScore != null && aScore != null) {
                        val hRes = when {
                            hScore > aScore -> "W"
                            hScore < aScore -> "L"
                            else -> "D"
                        }
                        val aRes = when {
                            aScore > hScore -> "W"
                            aScore < hScore -> "L"
                            else -> "D"
                        }
                        val hKey = normalizeTeamKey(m.home.name)
                        val aKey = normalizeTeamKey(m.away.name)
                        recentByTeamKey.getOrPut(hKey) { ArrayList() }.add(
                            TeamRecentMatch(m.kickoffMillis, m.away.shortName, "$hScore - $aScore", hRes, true, m.leagueName)
                        )
                        recentByTeamKey.getOrPut(aKey) { ArrayList() }.add(
                            TeamRecentMatch(m.kickoffMillis, m.home.shortName, "$hScore - $aScore", aRes, false, m.leagueName)
                        )
                    }
                }

                val zonesSeen = LinkedHashMap<String, String>()
                val totalTeams = baseTable.rows.size
                val enrichedRows = baseTable.rows.map { row ->
                    val normKey = normalizeTeamKey(row.teamName)
                    val liveText = liveByKey[normKey].orEmpty()
                    val computedForm = recentByTeamKey[normKey]?.take(5)?.map { it.result }?.reversed().orEmpty()
                    val zoneLabel = localizeZoneLabel(row.noteDescription).ifBlank {
                        when {
                            slug == "idn.1" && row.rank == 1 -> "Juara / AFC Champions League"
                            slug == "idn.1" && row.rank == 2 -> "Kompetisi Asia (AFC)"
                            slug == "idn.1" && totalTeams >= 16 && row.rank > totalTeams - 3 -> "Zona Degradasi"
                            slug in setOf("eng.1", "esp.1", "ita.1", "ger.1", "fra.1") && row.rank <= 4 -> "Liga Champions (UCL)"
                            slug in setOf("eng.1", "esp.1", "ita.1", "ger.1", "fra.1") && row.rank == 5 -> "Liga Europa (UEL)"
                            slug in setOf("eng.1", "esp.1", "ita.1", "ger.1", "fra.1") && totalTeams >= 16 && row.rank > totalTeams - 3 -> "Zona Degradasi"
                            else -> ""
                        }
                    }
                    val zoneHex = row.zoneColorHex.ifBlank {
                        when {
                            zoneLabel.contains("Champions", true) -> "#2563EB"
                            zoneLabel.contains("Europa", true) || zoneLabel.contains("Asia", true) -> "#EA580C"
                            zoneLabel.contains("Conference", true) -> "#059669"
                            zoneLabel.contains("Degradasi", true) -> "#DC2626"
                            else -> ""
                        }
                    }
                    if (zoneHex.isNotBlank() && zoneLabel.isNotBlank()) {
                        zonesSeen.putIfAbsent(zoneHex.lowercase(Locale.US), zoneLabel)
                    }
                    row.copy(
                        zoneColorHex = zoneHex,
                        noteDescription = zoneLabel,
                        recentForm = row.recentForm.ifEmpty { computedForm },
                        isPlayingLive = liveText.isNotBlank(),
                        liveScoreText = liveText
                    )
                }.sortedWith(
                    compareBy<StandingRow> { it.rank }
                        .thenByDescending { it.points }
                        .thenByDescending { it.goalDiff }
                )

                val mappedRecent = LinkedHashMap<String, List<TeamRecentMatch>>()
                val mappedNext = LinkedHashMap<String, FootballMatch>()
                enrichedRows.forEach { row ->
                    val normKey = normalizeTeamKey(row.teamName)
                    val rowKey = row.teamId.ifBlank { row.shortName.lowercase(Locale.US) }
                    recentByTeamKey[normKey]?.take(5)?.let { mappedRecent[rowKey] = it }
                    nextByTeamKey[normKey]?.let { mappedNext[rowKey] = it }
                }

                LeagueStandingsTable(
                    leagueSlug = slug,
                    leagueName = baseTable.leagueName,
                    seasonLabel = baseTable.seasonLabel,
                    rows = enrichedRows,
                    zones = zonesSeen.map { (hex, label) -> StandingZoneLegend(hex, label) },
                    liveMatchCount = liveNow.size,
                    syncedAtMillis = System.currentTimeMillis(),
                    recentTeamMatches = mappedRecent,
                    nextTeamMatch = mappedNext
                )
            }
        }

    suspend fun fetchStandings(leagueSlug: String): Result<List<StandingRow>> =
        fetchLeagueStandingsTable(leagueSlug).map { it.rows }

    suspend fun loadTeamLogo(url: String): ImageBitmap? {
        if (url.isBlank()) return null
        logoCache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 6_000
                    readTimeout = 6_000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android) HarmoniApp/1.0")
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val bytes = conn.inputStream.use { it.readBytes() }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
                    val img = bmp.asImageBitmap()
                    logoCache.put(url, img)
                    img
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
    }
}
