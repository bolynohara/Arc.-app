package com.example.core.sports

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * REST client for API-Football v3 (`https://v3.football.api-sports.io`)
 * authenticated via the `x-apisports-key` header using `BuildConfig.API_SPORTS_FOOTBALL_KEY`
 * (configured in the AI Studio Secrets panel).
 */
object ApiSportsFootballClient {

    private const val BASE_URL = "https://v3.football.api-sports.io"
    private const val PLACEHOLDER_KEY = "MY_API_SPORTS_FOOTBALL_KEY"
    const val ID_PREFIX = "as_"
    private const val MAX_REDIRECTS = 5

    val LEAGUE_ID_TO_SLUG: Map<Int, String> = mapOf(
        39 to "eng.1",
        140 to "esp.1",
        135 to "ita.1",
        78 to "ger.1",
        61 to "fra.1",
        2 to "uefa.champions",
        3 to "uefa.europa",
        848 to "uefa.europa.conf",
        88 to "ned.1",
        94 to "por.1",
        253 to "usa.1",
        274 to "idn.1"
    )

    val SLUG_TO_LEAGUE_ID: Map<String, Int> = LEAGUE_ID_TO_SLUG.entries
        .associate { (id, slug) -> slug to id }

    private val CALENDAR_YEAR_SLUGS = setOf("usa.1")

    private fun resolveApiKey(): String {
        val raw = BuildConfig.API_SPORTS_FOOTBALL_KEY.trim()
        return if (raw.isNotEmpty() && raw != PLACEHOLDER_KEY) raw else ""
    }

    val isConfigured: Boolean
        get() = resolveApiKey().isNotEmpty()

    private fun httpGetString(path: String, timeoutMs: Int = 10_000): String {
        val apiKey = resolveApiKey()
        if (apiKey.isEmpty()) {
            throw IllegalStateException("API_SPORTS_FOOTBALL_KEY belum dikonfigurasi")
        }
        var currentUrl = "$BASE_URL/$path"
        var redirects = 0
        while (true) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("x-apisports-key", apiKey)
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
                    if (code == 401 || code == 403) {
                        throw IllegalStateException(
                            "API-Football v3 menolak kunci API. Periksa API_SPORTS_FOOTBALL_KEY di panel Secrets AI Studio."
                        )
                    }
                    throw IllegalStateException("API-Football HTTP $code")
                }
                return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }
    }

    private fun extractApiError(root: JSONObject): String? {
        val errObj = root.optJSONObject("errors")
        if (errObj != null && errObj.length() > 0) {
            val keys = errObj.keys()
            val msgs = ArrayList<String>()
            while (keys.hasNext()) {
                val k = keys.next()
                val v = errObj.optString(k).trim()
                if (v.isNotEmpty()) msgs.add(v)
            }
            if (msgs.isNotEmpty()) return msgs.joinToString("; ")
        }
        val errArr = root.optJSONArray("errors")
        if (errArr != null && errArr.length() > 0) {
            val msgs = (0 until errArr.length()).mapNotNull { i ->
                errArr.optString(i).trim().takeIf { it.isNotEmpty() }
            }
            if (msgs.isNotEmpty()) return msgs.joinToString("; ")
        }
        return null
    }

    private fun cleanString(obj: JSONObject?, key: String): String {
        if (obj == null) return ""
        val value = obj.optString(key).trim()
        return if (value.equals("null", ignoreCase = true)) "" else value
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

    private fun parseTeam(obj: JSONObject?, scoreStr: String): FootballTeam {
        if (obj == null) return FootballTeam("", "Tim", "Tim", "TIM", "", scoreStr, "334155")
        val id = obj.optInt("id", 0)
        val name = cleanString(obj, "name").ifBlank { "Tim" }
        val logo = cleanString(obj, "logo")
        return FootballTeam(
            id = if (id > 0) "$ID_PREFIX$id" else "",
            name = name,
            shortName = name,
            abbreviation = makeAbbr(name),
            logoUrl = logo,
            score = scoreStr,
            colorHex = "334155"
        )
    }

    private fun parseFixtureObject(item: JSONObject): FootballMatch? {
        val fixture = item.optJSONObject("fixture") ?: return null
        val fixtureId = fixture.optLong("id", 0L)
        if (fixtureId <= 0L) return null

        val league = item.optJSONObject("league")
        val leagueId = league?.optInt("id", 0) ?: 0
        val leagueSlug = LEAGUE_ID_TO_SLUG[leagueId] ?: if (leagueId > 0) "as.$leagueId" else FootballEngine.ALL_LEAGUES_SLUG
        val leagueName = cleanString(league, "name").ifBlank {
            FootballEngine.LEAGUES.firstOrNull { it.slug == leagueSlug }?.name ?: "Sepak Bola"
        }

        val timestampSec = fixture.optLong("timestamp", 0L)
        val kickoffMillis = if (timestampSec > 0L) timestampSec * 1000L else 0L

        val status = fixture.optJSONObject("status")
        val statusShort = cleanString(status, "short").uppercase(Locale.US)
        val elapsed = status?.opt("elapsed")?.toString()?.takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()

        val isPostponed = statusShort in setOf("PST", "CANC", "ABD", "AWD", "WO", "SUSP", "INT")
        val isFinished = statusShort in setOf("FT", "AET", "PEN")
        val isLive = statusShort in setOf("1H", "2H", "HT", "ET", "BT", "P", "LIVE")

        val statusState = when {
            isLive -> "in"
            isFinished -> "post"
            else -> "pre"
        }
        val statusDetail = when {
            isLive && statusShort == "HT" -> "HT"
            isLive && elapsed.isNotEmpty() -> "$elapsed'"
            isLive -> statusShort.ifBlank { "LIVE" }
            isFinished -> statusShort.ifBlank { "FT" }
            isPostponed -> statusShort
            else -> "NS"
        }

        val goals = item.optJSONObject("goals")
        val homeGoalRaw = goals?.opt("home")?.toString()?.takeIf { it.isNotBlank() && !it.equals("null", true) }
        val awayGoalRaw = goals?.opt("away")?.toString()?.takeIf { it.isNotBlank() && !it.equals("null", true) }
        val homeScore = if (isLive || isFinished) homeGoalRaw ?: "0" else "-"
        val awayScore = if (isLive || isFinished) awayGoalRaw ?: "0" else "-"

        val venue = cleanString(fixture.optJSONObject("venue"), "name")
        val teams = item.optJSONObject("teams")
        val home = parseTeam(teams?.optJSONObject("home"), homeScore)
        val away = parseTeam(teams?.optJSONObject("away"), awayScore)
        val broadcasts = FootballEngine.resolveBroadcastChannels(leagueSlug, emptyList())

        return FootballMatch(
            id = "$ID_PREFIX$fixtureId",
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

    private fun parseFixturesArray(arr: JSONArray?): List<FootballMatch> {
        if (arr == null) return emptyList()
        val list = ArrayList<FootballMatch>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            parseFixtureObject(obj)?.let { list.add(it) }
        }
        return list
    }

    private fun parseEvents(arr: JSONArray?, homeTeamId: Int): List<MatchKeyEvent> {
        if (arr == null) return emptyList()
        val list = ArrayList<MatchKeyEvent>(arr.length())
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val time = e.optJSONObject("time")
            val elapsed = time?.optInt("elapsed", 0) ?: 0
            val extra = time?.optInt("extra", 0) ?: 0
            val minute = when {
                elapsed > 0 && extra > 0 -> "$elapsed+$extra'"
                elapsed > 0 -> "$elapsed'"
                else -> ""
            }
            val rawType = cleanString(e, "type").lowercase(Locale.US)
            val detail = cleanString(e, "detail")
            val player = cleanString(e.optJSONObject("player"), "name")
            val assist = cleanString(e.optJSONObject("assist"), "name")
            val eventTeamId = e.optJSONObject("team")?.optInt("id", 0) ?: 0
            val type = when {
                rawType.contains("goal") -> "goal"
                rawType.contains("card") && detail.contains("Red", ignoreCase = true) -> "red"
                rawType.contains("card") -> "yellow"
                rawType.contains("subst") -> "sub"
                else -> "other"
            }
            val desc = buildString {
                if (player.isNotBlank()) append(player)
                if (detail.isNotBlank()) {
                    if (isNotEmpty()) append(" • ")
                    append(detail)
                }
                if (assist.isNotBlank() && type == "goal") {
                    append(" (Assist: $assist)")
                }
            }.ifBlank { rawType }
            list.add(
                MatchKeyEvent(
                    minute = minute,
                    type = type,
                    description = desc,
                    isHome = if (homeTeamId > 0 && eventTeamId > 0) eventTeamId == homeTeamId else null
                )
            )
        }
        return list
    }

    private fun candidateSeasons(leagueSlug: String): List<Int> {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH)
        return if (leagueSlug in CALENDAR_YEAR_SLUGS) {
            listOf(year, year - 1)
        } else {
            val start = if (month >= Calendar.JULY) year else year - 1
            listOf(start, start - 1)
        }
    }

    private fun zoneColorForDescription(desc: String): String {
        val d = desc.lowercase(Locale.US)
        return when {
            d.contains("champions league") -> "#2563EB"
            d.contains("europa league") || d.contains("afc") -> "#EA580C"
            d.contains("conference league") -> "#059669"
            d.contains("relegation") -> "#DC2626"
            d.contains("promotion") || d.contains("playoff") || d.contains("play-off") -> "#2563EB"
            else -> ""
        }
    }

    /**
     * Fetches live matches via `GET /fixtures?live=all`.
     */
    suspend fun fetchLiveMatches(
        leagueSlug: String = FootballEngine.ALL_LEAGUES_SLUG
    ): Result<List<FootballMatch>> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.success(emptyList())
        runCatching {
            val root = JSONObject(httpGetString("fixtures?live=all"))
            extractApiError(root)?.let { throw IllegalStateException("API-Football: $it") }
            val parsed = parseFixturesArray(root.optJSONArray("response"))
            if (leagueSlug == FootballEngine.ALL_LEAGUES_SLUG) {
                parsed.filter { SLUG_TO_LEAGUE_ID.containsKey(it.leagueSlug) }
            } else {
                parsed.filter { it.leagueSlug == leagueSlug }
            }
        }
    }

    /**
     * Fetches fixtures for a UTC date (`yyyy-MM-dd`) via `GET /fixtures?date={dateIso}`.
     */
    suspend fun fetchMatchesByDate(
        leagueSlug: String,
        dateIso: String
    ): Result<List<FootballMatch>> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.success(emptyList())
        runCatching {
            val root = JSONObject(httpGetString("fixtures?date=$dateIso"))
            extractApiError(root)?.let { throw IllegalStateException("API-Football: $it") }
            val parsed = parseFixturesArray(root.optJSONArray("response"))
            if (leagueSlug == FootballEngine.ALL_LEAGUES_SLUG) {
                parsed.filter { SLUG_TO_LEAGUE_ID.containsKey(it.leagueSlug) }
            } else {
                parsed.filter { it.leagueSlug == leagueSlug }
            }
        }
    }

    /**
     * Fetches detailed fixture info (`GET /fixtures?id={fixtureId}`) including referee, venue, and events.
     */
    suspend fun fetchMatchDetail(match: FootballMatch): Result<FootballMatchDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                val cleanId = match.id.removePrefix(ID_PREFIX).trim()
                if (!isConfigured || cleanId.isEmpty()) {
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
                val root = JSONObject(httpGetString("fixtures?id=$cleanId"))
                extractApiError(root)?.let { throw IllegalStateException("API-Football: $it") }
                val item = root.optJSONArray("response")?.optJSONObject(0)
                val updatedMatch = item?.let { parseFixtureObject(it) } ?: match
                val fixture = item?.optJSONObject("fixture")
                val venue = cleanString(fixture?.optJSONObject("venue"), "name").ifBlank { updatedMatch.venue }
                val referee = cleanString(fixture, "referee")
                val homeTeamId = item?.optJSONObject("teams")?.optJSONObject("home")?.optInt("id", 0) ?: 0
                val events = parseEvents(item?.optJSONArray("events"), homeTeamId)
                val inlineStats = item?.optJSONArray("statistics")
                val statsArr = if (inlineStats != null && inlineStats.length() >= 2) {
                    inlineStats
                } else {
                    runCatching {
                        val statsRoot = JSONObject(httpGetString("fixtures/statistics?fixture=$cleanId"))
                        if (extractApiError(statsRoot) == null) statsRoot.optJSONArray("response") else null
                    }.getOrNull()
                }
                val stats = parseStatistics(statsArr, homeTeamId)
                FootballMatchDetail(
                    match = updatedMatch,
                    venue = venue,
                    referee = referee,
                    attendance = "",
                    events = events,
                    stats = stats,
                    homeLineup = null,
                    awayLineup = null,
                    broadcasts = updatedMatch.broadcasts,
                    h2h = null
                )
            }
        }

    private fun parseStatNumeric(raw: String): Double {
        return raw.replace("%", "").trim().toDoubleOrNull() ?: 0.0
    }

    private fun parseStatistics(arr: JSONArray?, homeTeamId: Int): List<MatchStatRow> {
        if (arr == null || arr.length() < 2) return emptyList()
        val first = arr.optJSONObject(0) ?: return emptyList()
        val second = arr.optJSONObject(1) ?: return emptyList()
        val firstId = first.optJSONObject("team")?.optInt("id", 0) ?: 0
        val homeObj = if (homeTeamId > 0 && firstId != homeTeamId) second else first
        val awayObj = if (homeObj === first) second else first

        fun toMap(teamObj: JSONObject): Map<String, String> {
            val map = LinkedHashMap<String, String>()
            val stats = teamObj.optJSONArray("statistics") ?: return map
            for (i in 0 until stats.length()) {
                val entry = stats.optJSONObject(i) ?: continue
                val type = cleanString(entry, "type")
                val value = entry.opt("value")?.toString()?.trim().orEmpty()
                if (type.isNotEmpty() && value.isNotEmpty() && !value.equals("null", true)) {
                    map[type.lowercase(Locale.US)] = value
                }
            }
            return map
        }

        val homeMap = toMap(homeObj)
        val awayMap = toMap(awayObj)
        val mapping = listOf(
            "ball possession" to "Penguasaan Bola",
            "shots on goal" to "Tendangan ke Gawang",
            "total shots" to "Total Tembakan",
            "fouls" to "Pelanggaran",
            "corner kicks" to "Tendangan Sudut",
            "offsides" to "Offside",
            "yellow cards" to "Kartu Kuning",
            "red cards" to "Kartu Merah"
        )
        val rows = ArrayList<MatchStatRow>()
        for ((apiKey, label) in mapping) {
            val hVal = homeMap[apiKey] ?: continue
            val aVal = awayMap[apiKey] ?: continue
            val hNum = parseStatNumeric(hVal)
            val aNum = parseStatNumeric(aVal)
            val sum = hNum + aNum
            if (sum <= 0.0) continue
            rows.add(
                MatchStatRow(
                    label = label,
                    homeValue = hVal,
                    awayValue = aVal,
                    homeFraction = (hNum / sum).toFloat().coerceIn(0f, 1f)
                )
            )
        }
        return rows
    }

    /**
     * Fetches league standings via `GET /standings?league={leagueId}&season={year}`.
     */
    suspend fun fetchLeagueStandings(leagueSlug: String): Result<LeagueStandingsTable> =
        withContext(Dispatchers.IO) {
            if (!isConfigured) {
                return@withContext Result.failure(IllegalStateException("API_SPORTS_FOOTBALL_KEY belum aktif"))
            }
            runCatching {
                val leagueId = SLUG_TO_LEAGUE_ID[leagueSlug]
                    ?: throw IllegalStateException("Liga belum didukung di API-Football v3.")
                var lastErr: String? = null
                for (season in candidateSeasons(leagueSlug)) {
                    val root = JSONObject(httpGetString("standings?league=$leagueId&season=$season"))
                    val apiErr = extractApiError(root)
                    if (apiErr != null) {
                        lastErr = apiErr
                        continue
                    }
                    val leagueObj = root.optJSONArray("response")?.optJSONObject(0)?.optJSONObject("league")
                    val standingsOuter = leagueObj?.optJSONArray("standings")
                    val standingsArr = standingsOuter?.optJSONArray(0)
                    if (standingsArr == null || standingsArr.length() == 0) continue

                    val leagueName = cleanString(leagueObj, "name").ifBlank {
                        FootballEngine.LEAGUES.firstOrNull { it.slug == leagueSlug }?.name ?: "Liga"
                    }
                    val rows = ArrayList<StandingRow>(standingsArr.length())
                    for (i in 0 until standingsArr.length()) {
                        val row = standingsArr.optJSONObject(i) ?: continue
                        val teamObj = row.optJSONObject("team")
                        val teamId = teamObj?.optInt("id", 0) ?: 0
                        val teamName = cleanString(teamObj, "name").ifBlank { "Tim" }
                        val logo = cleanString(teamObj, "logo")
                        val all = row.optJSONObject("all")
                        val goals = all?.optJSONObject("goals")
                        val gf = goals?.optInt("for", 0) ?: 0
                        val ga = goals?.optInt("against", 0) ?: 0
                        val formRaw = cleanString(row, "form").uppercase(Locale.US)
                        val formList = formRaw.mapNotNull { ch ->
                            if (ch == 'W' || ch == 'D' || ch == 'L') ch.toString() else null
                        }
                        val desc = cleanString(row, "description")
                        rows.add(
                            StandingRow(
                                rank = row.optInt("rank", i + 1),
                                teamName = teamName,
                                shortName = teamName,
                                logoUrl = logo,
                                played = all?.optInt("played", 0) ?: 0,
                                wins = all?.optInt("win", 0) ?: 0,
                                draws = all?.optInt("draw", 0) ?: 0,
                                losses = all?.optInt("lose", 0) ?: 0,
                                goalDiff = row.optInt("goalsDiff", gf - ga),
                                points = row.optInt("points", 0),
                                zoneColorHex = zoneColorForDescription(desc),
                                teamId = if (teamId > 0) "$ID_PREFIX$teamId" else "",
                                abbreviation = makeAbbr(teamName),
                                goalsFor = gf,
                                goalsAgainst = ga,
                                noteDescription = desc,
                                recentForm = formList
                            )
                        )
                    }
                    return@runCatching LeagueStandingsTable(
                        leagueSlug = leagueSlug,
                        leagueName = leagueName,
                        seasonLabel = season.toString(),
                        rows = rows,
                        zones = emptyList(),
                        liveMatchCount = 0,
                        syncedAtMillis = System.currentTimeMillis()
                    )
                }
                throw IllegalStateException(lastErr ?: "Klasemen liga ini belum tersedia di API-Football v3.")
            }
        }
}
