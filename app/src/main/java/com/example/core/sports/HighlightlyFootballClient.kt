package com.example.core.sports

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap

/**
 * REST client for Highlightly Football API (`https://sports.highlightly.net/football`)
 * authenticated via `BuildConfig.HIGHLIGHTLY_API_KEY` (configured in AI Studio Secrets panel).
 * Gracefully returns empty results whenever the key is missing or still set to its placeholder.
 */
object HighlightlyFootballClient {

    private const val BASE_URL = "https://sports.highlightly.net/football"
    private const val PLACEHOLDER_KEY = "MY_HIGHLIGHTLY_API_KEY"
    const val ID_PREFIX = "hl_"

    private data class LeagueMeta(val leagueId: Int, val season: Int, val name: String)
    data class LeagueQuery(val country: String, val nameContains: String)

    private val leagueMetaCache = ConcurrentHashMap<String, LeagueMeta>()

    val SLUG_TO_QUERY: Map<String, LeagueQuery> = mapOf(
        "idn.1" to LeagueQuery("Indonesia", "Liga 1"),
        "eng.1" to LeagueQuery("England", "Premier League"),
        "esp.1" to LeagueQuery("Spain", "La Liga"),
        "ita.1" to LeagueQuery("Italy", "Serie A"),
        "ger.1" to LeagueQuery("Germany", "Bundesliga"),
        "fra.1" to LeagueQuery("France", "Ligue 1"),
        "uefa.champions" to LeagueQuery("World", "UEFA Champions League"),
        "uefa.europa" to LeagueQuery("World", "UEFA Europa League"),
        "uefa.europa.conf" to LeagueQuery("World", "UEFA Conference League"),
        "ned.1" to LeagueQuery("Netherlands", "Eredivisie"),
        "por.1" to LeagueQuery("Portugal", "Primeira Liga"),
        "usa.1" to LeagueQuery("USA", "Major League Soccer")
    )

    private fun resolveApiKey(): String {
        val raw = BuildConfig.HIGHLIGHTLY_API_KEY.trim()
        return if (raw.isNotEmpty() && raw != PLACEHOLDER_KEY) raw else ""
    }

    val isConfigured: Boolean
        get() = resolveApiKey().isNotEmpty()

    private fun httpGetString(pathAndQuery: String, timeoutMs: Int = 10_000): String {
        val apiKey = resolveApiKey()
        if (apiKey.isEmpty()) throw IllegalStateException("HIGHLIGHTLY_API_KEY belum dikonfigurasi")
        val url = "$BASE_URL/$pathAndQuery"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("x-rapid-api", apiKey)
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) HarmoniApp/1.0")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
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

    private fun parseIsoMillis(raw: String): Long {
        if (raw.isBlank()) return 0L
        val cleaned = raw.trim()
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd'T'HH:mm:ss"
        )
        for (p in patterns) {
            val fmt = SimpleDateFormat(p, Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val parsed = runCatching { fmt.parse(cleaned)?.time }.getOrNull()
            if (parsed != null) return parsed
        }
        return 0L
    }

    private fun inferSlugFromLeagueName(rawName: String, countryName: String): String {
        val n = rawName.lowercase(Locale.US)
        val c = countryName.lowercase(Locale.US)
        return when {
            n.contains("champions league") && !n.contains("women") -> "uefa.champions"
            n.contains("europa league") && !n.contains("women") -> "uefa.europa"
            n.contains("conference league") -> "uefa.europa.conf"
            c.contains("indonesia") && (n.contains("liga 1") || n.contains("bri liga")) -> "idn.1"
            c.contains("england") && n == "premier league" -> "eng.1"
            c.contains("spain") && (n == "la liga" || n == "laliga") -> "esp.1"
            c.contains("italy") && n == "serie a" -> "ita.1"
            c.contains("germany") && n == "bundesliga" -> "ger.1"
            c.contains("france") && n == "ligue 1" -> "fra.1"
            c.contains("netherlands") && n == "eredivisie" -> "ned.1"
            c.contains("portugal") && n.contains("primeira liga") -> "por.1"
            c.contains("usa") && (n.contains("major league soccer") || n == "mls") -> "usa.1"
            else -> "hl.${rawName.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "_").trim('_').take(16)}"
        }
    }

    private fun parseScorePair(currentScore: String): Pair<String, String> {
        val cleaned = currentScore.trim()
        if (cleaned.isEmpty() || cleaned.equals("null", true)) return "-" to "-"
        val parts = cleaned.split(Regex("\\s*[-:]\\s*"))
        if (parts.size >= 2) {
            val h = parts[0].trim().takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } } ?: "-"
            val a = parts[1].trim().takeIf { it.isNotEmpty() && it.all { c -> c.isDigit() } } ?: "-"
            return h to a
        }
        return "-" to "-"
    }

    private fun parseTeam(obj: JSONObject?, scoreStr: String): FootballTeam {
        if (obj == null) return FootballTeam("", "Tim", "Tim", "TIM", "", scoreStr, "334155")
        val id = obj.optInt("id", 0)
        val fullName = obj.optString("name").ifBlank { "Tim" }
        val logo = obj.optString("logo").takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
        return FootballTeam(
            id = if (id > 0) "$ID_PREFIX$id" else "",
            name = fullName,
            shortName = fullName,
            abbreviation = makeAbbr(fullName),
            logoUrl = logo,
            score = scoreStr,
            colorHex = "334155"
        )
    }

    private fun parseMatchesResponse(rawJson: String, fallbackLeagueSlug: String? = null): List<FootballMatch> {
        val trimmed = rawJson.trim()
        val arr = when {
            trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("data") ?: JSONArray()
            trimmed.startsWith("[") -> JSONArray(trimmed)
            else -> JSONArray()
        }
        val list = ArrayList<FootballMatch>(arr.length())
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val matchId = m.optLong("id", 0L)
            if (matchId <= 0L) continue

            val leagueField: Any? = m.opt("league")
            val leagueName = when (leagueField) {
                is JSONObject -> leagueField.optString("name").ifBlank { "Sepak Bola" }
                is String -> leagueField.ifBlank { "Sepak Bola" }
                null -> "Sepak Bola"
                else -> "Sepak Bola"
            }
            val countryObj = m.optJSONObject("country")
            val countryName = countryObj?.optString("name").orEmpty()
            val leagueSlug = fallbackLeagueSlug ?: inferSlugFromLeagueName(leagueName, countryName)

            val kickoffMillis = parseIsoMillis(m.optString("date"))
            val stateObj = m.optJSONObject("state")
            val desc = stateObj?.optString("description").orEmpty().trim()
            val descLower = desc.lowercase(Locale.US)
            val clockRaw = stateObj?.optInt("clock", -1)?.takeIf { it >= 0 }
                ?: m.optInt("clock", -1).takeIf { it >= 0 }

            val isPostponed = descLower.contains("postponed") ||
                descLower.contains("cancel") ||
                descLower.contains("suspend")
            val isLive = descLower.contains("first half") ||
                descLower.contains("second half") ||
                descLower.contains("half time") ||
                descLower.contains("halftime") ||
                descLower.contains("in play") ||
                descLower.contains("extra time") ||
                descLower.contains("penalt") ||
                descLower.contains("live")
            val isFinished = (descLower.contains("finished") ||
                descLower.contains("full time") ||
                descLower == "ft" ||
                descLower == "aet") && !isPostponed

            val statusState = when {
                isLive -> "in"
                isFinished -> "post"
                else -> "pre"
            }
            val statusDetail = when {
                descLower.contains("half time") || descLower.contains("halftime") -> "HT"
                isLive && clockRaw != null -> "$clockRaw'"
                isLive -> desc.ifBlank { "LIVE" }
                isFinished -> "FT"
                isPostponed -> desc.ifBlank { "Postponed" }
                else -> "NS"
            }

            val currentScore = stateObj?.optJSONObject("score")?.optString("current").orEmpty()
            val (homeScore, awayScore) = if (isLive || isFinished) parseScorePair(currentScore) else ("-" to "-")

            val venueObj = m.optJSONObject("venue")
            val venue = venueObj?.optString("name")?.takeIf { !it.equals("null", true) }.orEmpty()
            val home = parseTeam(m.optJSONObject("homeTeam"), homeScore)
            val away = parseTeam(m.optJSONObject("awayTeam"), awayScore)
            val broadcasts = FootballEngine.resolveBroadcastChannels(leagueSlug, emptyList())

            list.add(
                FootballMatch(
                    id = "$ID_PREFIX$matchId",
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
            )
        }
        return list
    }

    private fun resolveLeagueMeta(leagueSlug: String): LeagueMeta? {
        leagueMetaCache[leagueSlug]?.let { return it }
        val q = SLUG_TO_QUERY[leagueSlug] ?: return null
        val params = buildString {
            append("countryName=").append(URLEncoder.encode(q.country, "UTF-8"))
            append("&leagueName=").append(URLEncoder.encode(q.nameContains, "UTF-8"))
            append("&limit=20")
        }
        val raw = runCatching { httpGetString("leagues?$params") }.getOrNull() ?: return null
        val trimmed = raw.trim()
        val arr = when {
            trimmed.startsWith("{") -> JSONObject(trimmed).optJSONArray("data") ?: JSONArray()
            trimmed.startsWith("[") -> JSONArray(trimmed)
            else -> JSONArray()
        }
        for (i in 0 until arr.length()) {
            val l = arr.optJSONObject(i) ?: continue
            val name = l.optString("name")
            if (!name.contains(q.nameContains, ignoreCase = true) && !q.nameContains.contains(name, ignoreCase = true)) {
                continue
            }
            if (name.contains("women", true) || name.contains("u19", true) || name.contains("u20", true) ||
                name.contains("u21", true) || name.contains("liga 2", true) || name.contains("liga 3", true)
            ) continue
            val id = l.optInt("id", 0)
            if (id <= 0) continue
            val seasonsArr = l.optJSONArray("seasons")
            var latestSeason = 0
            if (seasonsArr != null) {
                for (s in 0 until seasonsArr.length()) {
                    val sVal = seasonsArr.optJSONObject(s)?.optInt("season", 0) ?: 0
                    if (sVal > latestSeason) latestSeason = sVal
                }
            }
            if (latestSeason <= 0) latestSeason = 2026
            val meta = LeagueMeta(id, latestSeason, name.ifBlank { q.nameContains })
            leagueMetaCache[leagueSlug] = meta
            return meta
        }
        return null
    }

    suspend fun fetchMatchesByDate(
        leagueSlug: String,
        dateIso: String
    ): Result<List<FootballMatch>> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.success(emptyList())
        runCatching {
            val tz = URLEncoder.encode(TimeZone.getDefault().id.ifBlank { "UTC" }, "UTF-8")
            val encDate = URLEncoder.encode(dateIso, "UTF-8")
            val query = if (leagueSlug == FootballEngine.ALL_LEAGUES_SLUG) {
                "matches?date=$encDate&timezone=$tz&limit=100"
            } else {
                val meta = resolveLeagueMeta(leagueSlug)
                val q = SLUG_TO_QUERY[leagueSlug]
                when {
                    meta != null -> "matches?date=$encDate&leagueId=${meta.leagueId}&timezone=$tz&limit=50"
                    q != null -> "matches?date=$encDate&countryName=${URLEncoder.encode(q.country, "UTF-8")}&leagueName=${URLEncoder.encode(q.nameContains, "UTF-8")}&timezone=$tz&limit=50"
                    else -> return@runCatching emptyList()
                }
            }
            val raw = httpGetString(query)
            val parsed = parseMatchesResponse(
                raw,
                fallbackLeagueSlug = if (leagueSlug == FootballEngine.ALL_LEAGUES_SLUG) null else leagueSlug
            )
            if (leagueSlug == FootballEngine.ALL_LEAGUES_SLUG) {
                val topSlugs = SLUG_TO_QUERY.keys
                val topOnly = parsed.filter { it.leagueSlug in topSlugs }
                topOnly.ifEmpty { parsed.take(40) }
            } else {
                parsed
            }
        }
    }

    suspend fun fetchLeagueStandings(leagueSlug: String): Result<LeagueStandingsTable> =
        withContext(Dispatchers.IO) {
            if (!isConfigured) return@withContext Result.failure(IllegalStateException("HIGHLIGHTLY_API_KEY belum aktif"))
            runCatching {
                val meta = resolveLeagueMeta(leagueSlug)
                    ?: error("Liga tidak ditemukan di Highlightly")
                val raw = httpGetString("standings?leagueId=${meta.leagueId}&season=${meta.season}")
                val trimmed = raw.trim()
                val groupsArr = when {
                    trimmed.startsWith("[") -> JSONArray(trimmed)
                    trimmed.startsWith("{") -> {
                        val root = JSONObject(trimmed)
                        root.optJSONArray("groups") ?: root.optJSONArray("data") ?: JSONArray()
                    }
                    else -> JSONArray()
                }
                val firstGroup = groupsArr.optJSONObject(0) ?: error("Data klasemen Highlightly kosong")
                val standingsArr = firstGroup.optJSONArray("standings") ?: JSONArray()
                val rows = ArrayList<StandingRow>(standingsArr.length())

                for (i in 0 until standingsArr.length()) {
                    val r = standingsArr.optJSONObject(i) ?: continue
                    val teamObj = r.optJSONObject("team") ?: continue
                    val totalObj = r.optJSONObject("total") ?: JSONObject()
                    val homeObj = r.optJSONObject("home")
                    val awayObj = r.optJSONObject("away")
                    val rank = r.optInt("position", i + 1)
                    val teamId = teamObj.optInt("id", 0)
                    val teamName = teamObj.optString("name").ifBlank { "Klub" }
                    val logo = teamObj.optString("logo").takeIf { !it.equals("null", true) }.orEmpty()
                    val played = totalObj.optInt("games", 0)
                    val wins = totalObj.optInt("wins", 0)
                    val draws = totalObj.optInt("draws", 0)
                    val losses = totalObj.optInt("loses", totalObj.optInt("losses", 0))
                    val gf = totalObj.optInt("scoredGoals", 0)
                    val ga = totalObj.optInt("receivedGoals", 0)
                    val gd = gf - ga
                    val points = r.optInt("points", wins * 3 + draws)
                    val ppg = if (played > 0) points.toDouble() / played else 0.0
                    val homeRec = homeObj?.let {
                        "${it.optInt("wins", 0)}-${it.optInt("draws", 0)}-${it.optInt("loses", it.optInt("losses", 0))}"
                    }.orEmpty()
                    val awayRec = awayObj?.let {
                        "${it.optInt("wins", 0)}-${it.optInt("draws", 0)}-${it.optInt("loses", it.optInt("losses", 0))}"
                    }.orEmpty()

                    rows.add(
                        StandingRow(
                            rank = rank,
                            teamName = teamName,
                            shortName = teamName,
                            logoUrl = logo,
                            played = played,
                            wins = wins,
                            draws = draws,
                            losses = losses,
                            goalDiff = gd,
                            points = points,
                            zoneColorHex = "",
                            teamId = if (teamId > 0) "$ID_PREFIX$teamId" else "",
                            abbreviation = makeAbbr(teamName),
                            goalsFor = gf,
                            goalsAgainst = ga,
                            ppg = ppg,
                            homeRecord = homeRec,
                            awayRecord = awayRec
                        )
                    )
                }

                LeagueStandingsTable(
                    leagueSlug = leagueSlug,
                    leagueName = meta.name,
                    seasonLabel = "${meta.season}/${(meta.season + 1).toString().takeLast(2)}",
                    rows = rows.sortedBy { it.rank },
                    zones = emptyList(),
                    liveMatchCount = 0,
                    syncedAtMillis = System.currentTimeMillis()
                )
            }
        }

    suspend fun fetchMatchDetail(match: FootballMatch): Result<FootballMatchDetail> =
        withContext(Dispatchers.IO) {
            runCatching {
                val rawId = match.id.removePrefix(ID_PREFIX)
                val raw = httpGetString("matches/$rawId")
                val trimmed = raw.trim()
                val obj = when {
                    trimmed.startsWith("[") -> JSONArray(trimmed).optJSONObject(0) ?: JSONObject()
                    trimmed.startsWith("{") -> JSONObject(trimmed).let { it.optJSONObject("data") ?: it }
                    else -> JSONObject()
                }
                val venue = obj.optJSONObject("venue")?.optString("name")
                    ?.takeIf { it.isNotBlank() && !it.equals("null", true) }
                    ?: match.venue
                val referee = obj.optString("referee").takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()

                val eventsList = ArrayList<MatchKeyEvent>()
                val evArr = obj.optJSONArray("events")
                if (evArr != null) {
                    val homeIdNum = match.home.id.removePrefix(ID_PREFIX)
                    for (i in 0 until evArr.length()) {
                        val e = evArr.optJSONObject(i) ?: continue
                        val time = e.optString("time").ifBlank { e.optInt("minute", 0).takeIf { it > 0 }?.let { "$it'" }.orEmpty() }
                        val typeRaw = e.optString("type").lowercase(Locale.US)
                        val player = e.optString("player").ifBlank { e.optJSONObject("player")?.optString("name").orEmpty() }
                        val teamIdStr = e.optJSONObject("team")?.optInt("id", 0)?.toString().orEmpty()
                        val isHome = if (teamIdStr.isNotBlank() && homeIdNum.isNotBlank()) teamIdStr == homeIdNum else null
                        val type = when {
                            typeRaw.contains("goal") -> "goal"
                            typeRaw.contains("yellow") -> "yellow"
                            typeRaw.contains("red") -> "red"
                            typeRaw.contains("sub") -> "sub"
                            else -> "other"
                        }
                        val desc = listOf(e.optString("type"), player).filter { it.isNotBlank() }.joinToString(" • ")
                        if (desc.isNotBlank()) {
                            eventsList.add(MatchKeyEvent(time, type, desc, isHome))
                        }
                    }
                }

                val statsList = ArrayList<MatchStatRow>()
                val statsArr = obj.optJSONArray("statistics")
                if (statsArr != null && statsArr.length() >= 2) {
                    val hStats = statsArr.optJSONObject(0)?.optJSONArray("statistics")
                    val aStats = statsArr.optJSONObject(1)?.optJSONArray("statistics")
                    if (hStats != null && aStats != null) {
                        val count = minOf(hStats.length(), aStats.length())
                        for (i in 0 until count) {
                            val hs = hStats.optJSONObject(i) ?: continue
                            val aObj = aStats.optJSONObject(i) ?: continue
                            val label = hs.optString("displayName").ifBlank { hs.optString("name") }
                            val hvRaw = hs.optString("value").ifBlank { "0" }
                            val avRaw = aObj.optString("value").ifBlank { "0" }
                            val hNum = hvRaw.replace("%", "").toDoubleOrNull() ?: 0.0
                            val aNum = avRaw.replace("%", "").toDoubleOrNull() ?: 0.0
                            val sum = hNum + aNum
                            if (label.isNotBlank() && sum > 0.0) {
                                statsList.add(MatchStatRow(label, hvRaw, avRaw, (hNum / sum).toFloat()))
                            }
                        }
                    }
                }

                FootballMatchDetail(
                    match = match,
                    venue = venue,
                    referee = referee,
                    attendance = "",
                    events = eventsList,
                    stats = statsList,
                    homeLineup = null,
                    awayLineup = null,
                    broadcasts = match.broadcasts,
                    h2h = null
                )
            }
        }
}
