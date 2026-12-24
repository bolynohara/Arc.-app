package com.example.core.sports

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * REST client for TheSportsDB API v1 free tier (`https://www.thesportsdb.com/api/v1/json/123/`).
 * Supports:
 * - Event lookup (`lookupevent.php?id=...`)
 * - Daily soccer fixtures (`eventsday.php?d=YYYY-MM-DD&s=Soccer`)
 * - League upcoming & recent fixtures (`eventsnextleague.php`, `eventspastleague.php`)
 * - League standings (`lookuptable.php?l=...&s=...`)
 *
 * Uses TheSportsDB's official public free v1 key (`123`) so no Secrets setup is required.
 */
object TheSportsDbV1Client {

    private const val BASE_URL = "https://www.thesportsdb.com/api/v1/json/123"
    const val ID_PREFIX = "tsdb1_"
    private const val MAX_REDIRECTS = 5

    val LEAGUE_ID_TO_SLUG: Map<String, String> = TheSportsDbClient.LEAGUE_ID_TO_SLUG
    val SLUG_TO_LEAGUE_ID: Map<String, String> = TheSportsDbClient.SLUG_TO_LEAGUE_ID

    private val CALENDAR_YEAR_SLUGS = setOf("usa.1")

    /** Always ready out-of-the-box via TheSportsDB v1 public free endpoint. */
    val isConfigured: Boolean = true

    private fun httpGetString(path: String, timeoutMs: Int = 10_000): String {
        var currentUrl = "$BASE_URL/$path"
        var redirects = 0
        while (true) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("User-Agent", "Mozilla/5.0 (Android) HarmoniApp/1.0")
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                if (code in setOf(301, 302, 303, 307, 308) && redirects < MAX_REDIRECTS) {
                    val location = conn.getHeaderField("Location").orEmpty().trim()
                    if (location.isNotEmpty()) {
                        currentUrl = URL(URL(currentUrl), location).toString()
                        redirects++
                        continue
                    }
                }
                if (code !in 200..299) {
                    throw IllegalStateException("TheSportsDB v1 HTTP $code")
                }
                return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun cleanString(obj: JSONObject, vararg keys: String): String {
        for (key in keys) {
            val value = obj.optString(key).trim()
            if (value.isNotEmpty() && !value.equals("null", ignoreCase = true)) {
                return value
            }
        }
        return ""
    }

    private fun cleanScore(obj: JSONObject, key: String): String {
        val raw = obj.opt(key)?.toString()?.trim().orEmpty()
        return if (raw.isEmpty() || raw.equals("null", ignoreCase = true)) "-" else raw
    }

    private fun makeAbbr(name: String): String {
        val cleaned = name
            .replace(Regex("\\b(FC|CF|AFC|SC|AC|CD|UD|RC|RCD|SD|FK|SK|BVB)\\b", RegexOption.IGNORE_CASE), "")
            .trim()
        val parts = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> parts.take(3).joinToString("") { it.take(1) }.uppercase(Locale.US)
            parts.size == 1 -> parts[0].take(3).uppercase(Locale.US)
            else -> name.take(3).uppercase(Locale.US)
        }
    }

    private fun resolveLeagueSlug(leagueId: String, leagueName: String): String {
        LEAGUE_ID_TO_SLUG[leagueId]?.let { return it }
        val lower = leagueName.lowercase(Locale.US)
        return when {
            lower.contains("english premier league") || lower == "premier league" -> "eng.1"
            lower.contains("indonesian super league") || (lower.contains("liga 1") && lower.contains("indonesia")) -> "idn.1"
            lower.contains("la liga") || lower.contains("laliga") -> "esp.1"
            lower.contains("serie a") && lower.contains("ital") -> "ita.1"
            lower.contains("bundesliga") && lower.contains("german") -> "ger.1"
            lower.contains("ligue 1") && lower.contains("fren") -> "fra.1"
            lower.contains("champions league") && lower.contains("uefa") -> "uefa.champions"
            lower.contains("europa league") && lower.contains("uefa") -> "uefa.europa"
            lower.contains("conference league") && lower.contains("uefa") -> "uefa.europa.conf"
            lower.contains("eredivisie") -> "ned.1"
            lower.contains("primeira liga") -> "por.1"
            lower.contains("major league soccer") || lower == "mls" -> "usa.1"
            leagueId.isNotBlank() -> "tsdb1.$leagueId"
            else -> FootballEngine.ALL_LEAGUES_SLUG
        }
    }

    private fun parseKickoffMillis(timestamp: String, dateEvent: String, strTime: String): Long {
        val utc = TimeZone.getTimeZone("UTC")
        if (timestamp.isNotEmpty()) {
            val normalized = timestamp.replace('T', ' ').take(19)
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = utc
                }.parse(normalized)?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        if (dateEvent.isNotEmpty() && strTime.isNotEmpty()) {
            val normalizedTime = if (strTime.length == 5) "$strTime:00" else strTime.take(8)
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = utc
                }.parse("$dateEvent $normalizedTime")?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        if (dateEvent.isNotEmpty()) {
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                    timeZone = utc
                }.parse(dateEvent.take(10))?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
    }

    private fun parseEventObject(obj: JSONObject, soccerOnly: Boolean): FootballMatch? {
        val sport = cleanString(obj, "strSport")
        if (soccerOnly && sport.isNotEmpty() &&
            !sport.equals("Soccer", ignoreCase = true) &&
            !sport.equals("Football", ignoreCase = true)
        ) {
            return null
        }

        val eventId = cleanString(obj, "idEvent")
        if (eventId.isEmpty()) return null

        val leagueId = cleanString(obj, "idLeague")
        val rawLeagueName = cleanString(obj, "strLeague")
        val leagueSlug = resolveLeagueSlug(leagueId, rawLeagueName)
        val leagueName = rawLeagueName.ifBlank {
            FootballEngine.LEAGUES.firstOrNull { it.slug == leagueSlug }?.name ?: "Sepak Bola"
        }

        val timestamp = cleanString(obj, "strTimestamp")
        val dateEvent = cleanString(obj, "dateEvent")
        val strTime = cleanString(obj, "strTime")
        val kickoffMillis = parseKickoffMillis(timestamp, dateEvent, strTime)

        val rawStatus = cleanString(obj, "strStatus")
        val lowerStatus = rawStatus.lowercase(Locale.US)
        val postponedFlag = cleanString(obj, "strPostponed").equals("yes", ignoreCase = true)
        val rawHomeScore = cleanScore(obj, "intHomeScore")
        val rawAwayScore = cleanScore(obj, "intAwayScore")
        val hasScore = rawHomeScore != "-" && rawAwayScore != "-"

        val isPostponed = postponedFlag ||
            lowerStatus.contains("postponed") ||
            lowerStatus.contains("cancel") ||
            lowerStatus == "pst" ||
            lowerStatus == "canc"
        val isFinished = !isPostponed && (
            lowerStatus == "ft" ||
                lowerStatus == "aet" ||
                lowerStatus == "pen" ||
                lowerStatus.contains("finished") ||
                lowerStatus.contains("match finished") ||
                (lowerStatus.isEmpty() && hasScore && kickoffMillis > 0L && kickoffMillis < System.currentTimeMillis() - 2 * 3_600_000L)
            )
        val isLive = !isPostponed && !isFinished && (
            lowerStatus == "ht" ||
                lowerStatus == "1h" ||
                lowerStatus == "2h" ||
                lowerStatus == "et" ||
                lowerStatus == "live" ||
                lowerStatus.contains("half") ||
                lowerStatus.contains("in progress") ||
                lowerStatus.contains("'")
            )

        val statusState = when {
            isLive -> "in"
            isFinished -> "post"
            else -> "pre"
        }
        val statusDetail = when {
            isLive -> rawStatus.ifBlank { "LIVE" }
            isFinished -> rawStatus.uppercase(Locale.US).ifBlank { "FT" }
            isPostponed -> rawStatus.ifBlank { "Postponed" }
            else -> "NS"
        }

        val homeName = cleanString(obj, "strHomeTeam").ifBlank { "Tim" }
        val awayName = cleanString(obj, "strAwayTeam").ifBlank { "Tim" }
        val homeId = cleanString(obj, "idHomeTeam")
        val awayId = cleanString(obj, "idAwayTeam")
        val homeBadge = cleanString(obj, "strHomeTeamBadge")
        val awayBadge = cleanString(obj, "strAwayTeamBadge")
        val venue = cleanString(obj, "strVenue")

        val homeScore = if (isLive || isFinished || hasScore) rawHomeScore else "-"
        val awayScore = if (isLive || isFinished || hasScore) rawAwayScore else "-"

        val home = FootballTeam(
            id = if (homeId.isNotEmpty()) "$ID_PREFIX$homeId" else "",
            name = homeName,
            shortName = homeName,
            abbreviation = makeAbbr(homeName),
            logoUrl = homeBadge,
            score = homeScore,
            colorHex = "334155"
        )
        val away = FootballTeam(
            id = if (awayId.isNotEmpty()) "$ID_PREFIX$awayId" else "",
            name = awayName,
            shortName = awayName,
            abbreviation = makeAbbr(awayName),
            logoUrl = awayBadge,
            score = awayScore,
            colorHex = "334155"
        )
        val broadcasts = FootballEngine.resolveBroadcastChannels(leagueSlug, emptyList())

        return FootballMatch(
            id = "$ID_PREFIX$eventId",
            leagueSlug = leagueSlug,
            leagueName = leagueName,
            kickoffMillis = kickoffMillis,
            statusState = statusState,
            statusDetail = statusDetail,
            isLive = isLive,
            isFinished = isFinished,
            venue = venue,
            home = home,
            away = away,
            broadcasts = broadcasts
        )
    }

    private fun parseEventsArray(arr: JSONArray?, soccerOnly: Boolean): List<FootballMatch> {
        if (arr == null) return emptyList()
        val list = ArrayList<FootballMatch>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseEventObject(obj, soccerOnly)?.let { list.add(it) }
        }
        return list
    }

    private fun candidateSeasons(leagueSlug: String): List<String> {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) // 0-based
        return if (leagueSlug in CALENDAR_YEAR_SLUGS) {
            listOf(year.toString(), (year - 1).toString())
        } else {
            val primaryStart = if (month >= Calendar.JULY) year else year - 1
            listOf(
                "$primaryStart-${primaryStart + 1}",
                "${primaryStart - 1}-$primaryStart"
            )
        }
    }

    private fun zoneColorForDescription(desc: String): String {
        val d = desc.lowercase(Locale.US)
        return when {
            d.contains("champions league") -> "#2563EB"
            d.contains("europa league") || d.contains("afc") -> "#EA580C"
            d.contains("conference league") -> "#059669"
            d.contains("relegation") -> "#DC2626"
            d.contains("promotion") || d.contains("play off") || d.contains("playoff") -> "#2563EB"
            else -> ""
        }
    }

    /**
     * Looks up a single event by its TheSportsDB event ID using `lookupevent.php?id={eventId}`.
     */
    suspend fun lookupEvent(eventId: String, soccerOnly: Boolean = false): Result<FootballMatch?> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanId = eventId.removePrefix(ID_PREFIX).trim()
                if (cleanId.isEmpty()) return@runCatching null
                val raw = httpGetString("lookupevent.php?id=$cleanId")
                val arr = JSONObject(raw).optJSONArray("events")
                val obj = arr?.optJSONObject(0) ?: return@runCatching null
                parseEventObject(obj, soccerOnly)
            }
        }

    /**
     * Looks up multiple events in parallel via `lookupevent.php?id={eventId}`.
     */
    suspend fun lookupEvents(
        eventIds: List<String>,
        soccerOnly: Boolean = false
    ): Result<List<FootballMatch>> = withContext(Dispatchers.IO) {
        runCatching {
            coroutineScope {
                eventIds
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .distinct()
                    .map { id -> async { lookupEvent(id, soccerOnly).getOrNull() } }
                    .mapNotNull { it.await() }
            }
        }
    }

    /**
     * Fetches soccer fixtures for a given UTC date (`yyyy-MM-dd`) via `eventsday.php`.
     * When [leagueSlug] is [FootballEngine.ALL_LEAGUES_SLUG], keeps events belonging to
     * supported leagues so the feed stays focused on top competitions and Liga 1 Indonesia.
     */
    suspend fun fetchMatchesByDate(
        leagueSlug: String,
        dateIso: String
    ): Result<List<FootballMatch>> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = httpGetString("eventsday.php?d=$dateIso&s=Soccer")
            val parsed = parseEventsArray(JSONObject(raw).optJSONArray("events"), soccerOnly = true)
            if (leagueSlug == FootballEngine.ALL_LEAGUES_SLUG) {
                parsed.filter { SLUG_TO_LEAGUE_ID.containsKey(it.leagueSlug) }
            } else {
                parsed.filter { it.leagueSlug == leagueSlug }
            }
        }
    }

    /**
     * Fetches recent results and upcoming fixtures for a single league using
     * `eventspastleague.php` and `eventsnextleague.php`.
     */
    suspend fun fetchLeagueFixtures(leagueSlug: String): Result<List<FootballMatch>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val leagueId = SLUG_TO_LEAGUE_ID[leagueSlug]
                    ?: return@runCatching emptyList()
                coroutineScope {
                    val pastDef = async {
                        runCatching {
                            val raw = httpGetString("eventspastleague.php?id=$leagueId")
                            parseEventsArray(JSONObject(raw).optJSONArray("events"), soccerOnly = true)
                        }.getOrDefault(emptyList())
                    }
                    val nextDef = async {
                        runCatching {
                            val raw = httpGetString("eventsnextleague.php?id=$leagueId")
                            parseEventsArray(JSONObject(raw).optJSONArray("events"), soccerOnly = true)
                        }.getOrDefault(emptyList())
                    }
                    pastDef.await() + nextDef.await()
                }
            }
        }

    /**
     * Fetches detailed match info via `lookupevent.php?id={eventId}` (venue, referee, attendance, scores).
     */
    suspend fun fetchMatchDetail(match: FootballMatch): Result<FootballMatchDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanId = match.id.removePrefix(ID_PREFIX).trim()
                if (cleanId.isEmpty()) {
                    return@runCatching FootballMatchDetail(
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
                }
                val raw = httpGetString("lookupevent.php?id=$cleanId")
                val obj = JSONObject(raw).optJSONArray("events")?.optJSONObject(0)
                val updatedMatch = obj?.let { parseEventObject(it, soccerOnly = false) } ?: match
                val venue = obj?.let { cleanString(it, "strVenue") }.orEmpty().ifBlank { updatedMatch.venue }
                val referee = obj?.let { cleanString(it, "strOfficial") }.orEmpty()
                val attendance = obj?.let { cleanString(it, "intSpectators") }.orEmpty()
                FootballMatchDetail(
                    match = updatedMatch,
                    venue = venue,
                    referee = referee,
                    attendance = attendance,
                    events = emptyList(),
                    stats = emptyList(),
                    homeLineup = null,
                    awayLineup = null,
                    broadcasts = updatedMatch.broadcasts,
                    h2h = null
                )
            }
        }

    /**
     * Fetches league standings table via `lookuptable.php?l={leagueId}&s={season}`.
     */
    suspend fun fetchLeagueStandings(leagueSlug: String): Result<LeagueStandingsTable> =
        withContext(Dispatchers.IO) {
            runCatching {
                val leagueId = SLUG_TO_LEAGUE_ID[leagueSlug]
                    ?: throw IllegalStateException("Liga belum didukung di TheSportsDB v1.")
                val seasons = candidateSeasons(leagueSlug)
                var chosenSeason = seasons.first()
                var tableArr: JSONArray? = null
                for (season in seasons) {
                    val raw = httpGetString("lookuptable.php?l=$leagueId&s=$season")
                    val candidate = JSONObject(raw).optJSONArray("table")
                    if (candidate != null && candidate.length() > 0) {
                        tableArr = candidate
                        chosenSeason = season
                        break
                    }
                }
                if (tableArr == null || tableArr.length() == 0) {
                    throw IllegalStateException("Klasemen liga ini belum tersedia di TheSportsDB v1.")
                }

                val rows = ArrayList<StandingRow>(tableArr.length())
                var leagueName = FootballEngine.LEAGUES.firstOrNull { it.slug == leagueSlug }?.name ?: "Liga"
                for (i in 0 until tableArr.length()) {
                    val o = tableArr.optJSONObject(i) ?: continue
                    val rank = cleanString(o, "intRank").toIntOrNull() ?: (i + 1)
                    val teamId = cleanString(o, "idTeam")
                    val teamName = cleanString(o, "strTeam").ifBlank { "Tim" }
                    val badge = cleanString(o, "strBadge")
                    val formRaw = cleanString(o, "strForm").uppercase(Locale.US)
                    val formList = formRaw.mapNotNull { ch ->
                        if (ch == 'W' || ch == 'D' || ch == 'L') ch.toString() else null
                    }
                    val desc = cleanString(o, "strDescription")
                    val played = cleanString(o, "intPlayed").toIntOrNull() ?: 0
                    val wins = cleanString(o, "intWin").toIntOrNull() ?: 0
                    val draws = cleanString(o, "intDraw").toIntOrNull() ?: 0
                    val losses = cleanString(o, "intLoss").toIntOrNull() ?: 0
                    val gf = cleanString(o, "intGoalsFor").toIntOrNull() ?: 0
                    val ga = cleanString(o, "intGoalsAgainst").toIntOrNull() ?: 0
                    val gd = cleanString(o, "intGoalDifference").toIntOrNull() ?: (gf - ga)
                    val pts = cleanString(o, "intPoints").toIntOrNull() ?: 0
                    if (i == 0) {
                        cleanString(o, "strLeague").takeIf { it.isNotBlank() }?.let { leagueName = it }
                    }
                    rows.add(
                        StandingRow(
                            rank = rank,
                            teamName = teamName,
                            shortName = teamName,
                            logoUrl = badge,
                            played = played,
                            wins = wins,
                            draws = draws,
                            losses = losses,
                            goalDiff = gd,
                            points = pts,
                            zoneColorHex = zoneColorForDescription(desc),
                            teamId = if (teamId.isNotEmpty()) "$ID_PREFIX$teamId" else "",
                            abbreviation = makeAbbr(teamName),
                            goalsFor = gf,
                            goalsAgainst = ga,
                            noteDescription = desc,
                            recentForm = formList
                        )
                    )
                }

                LeagueStandingsTable(
                    leagueSlug = leagueSlug,
                    leagueName = leagueName,
                    seasonLabel = chosenSeason,
                    rows = rows,
                    zones = emptyList(),
                    liveMatchCount = 0,
                    syncedAtMillis = System.currentTimeMillis()
                )
            }
        }
}
