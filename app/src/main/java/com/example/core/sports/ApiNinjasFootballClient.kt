package com.example.core.sports

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * REST client for API-Ninjas Football (Soccer) endpoints (`/v1/soccermatches` and
 * `/v1/soccerstandings`) authenticated via `BuildConfig.API_NINJAS_API_KEY`
 * (configured in the AI Studio Secrets panel).
 * Gracefully returns empty results whenever the key is missing or still set to its placeholder.
 */
object ApiNinjasFootballClient {

    private const val BASE_URL = "https://api.api-ninjas.com/v1"
    private const val PLACEHOLDER_KEY = "MY_API_NINJAS_API_KEY"
    const val ID_PREFIX = "an_"

    val SLUG_TO_LEAGUE: Map<String, String> = mapOf(
        "eng.1" to "epl",
        "esp.1" to "laliga",
        "ita.1" to "seriea",
        "ger.1" to "bundesliga",
        "fra.1" to "ligue1",
        "uefa.champions" to "ucl",
        "uefa.europa" to "uel",
        "uefa.europa.conf" to "uecl",
        "ned.1" to "eredivisie",
        "por.1" to "primeiraliga",
        "usa.1" to "mls"
    )

    val LEAGUE_TO_SLUG: Map<String, String> = SLUG_TO_LEAGUE.entries.associate { (k, v) -> v to k }

    private val CORE_MULTI_LEAGUES = listOf("epl", "laliga", "seriea", "bundesliga", "ligue1", "ucl", "uel")

    private fun resolveApiKey(): String {
        val raw = BuildConfig.API_NINJAS_API_KEY.trim()
        return if (raw.isNotEmpty() && raw != PLACEHOLDER_KEY) raw else ""
    }

    val isConfigured: Boolean
        get() = resolveApiKey().isNotEmpty()

    private fun httpGetString(pathAndQuery: String, timeoutMs: Int = 10_000): String {
        val apiKey = resolveApiKey()
        if (apiKey.isEmpty()) throw IllegalStateException("API_NINJAS_API_KEY belum dikonfigurasi")
        val conn = (URL("$BASE_URL/$pathAndQuery").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("X-Api-Key", apiKey)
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

    private fun parseKickoffMillis(dateStr: String, timeStr: String): Long {
        val d = dateStr.trim()
        val t = timeStr.trim()
        val candidates = buildList {
            if (d.contains("T")) add(d)
            if (t.contains("T")) add(t)
            if (d.isNotEmpty() && t.isNotEmpty()) {
                add("$d $t")
                add("${d}T$t")
            }
            if (d.isNotEmpty()) add(d)
        }
        val patterns = listOf(
            "yyyy-MM-dd'T'HH:mm:ssXXX",
            "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
            "yyyy-MM-dd'T'HH:mm:ss'Z'",
            "yyyy-MM-dd'T'HH:mm:ss",
            "yyyy-MM-dd'T'HH:mm'Z'",
            "yyyy-MM-dd HH:mm:ss",
            "yyyy-MM-dd HH:mm",
            "yyyy-MM-dd hh:mm a",
            "yyyy-MM-dd"
        )
        for (raw in candidates) {
            for (p in patterns) {
                val fmt = SimpleDateFormat(p, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }
                val parsed = runCatching { fmt.parse(raw)?.time }.getOrNull()
                if (parsed != null) return parsed
            }
        }
        return 0L
    }

    private fun parseTeam(obj: JSONObject?, scoreStr: String): FootballTeam {
        if (obj == null) return FootballTeam("", "Tim", "Tim", "TIM", "", scoreStr, "334155")
        val id = obj.optString("team_id").takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
        val fullName = obj.optString("name").ifBlank { "Tim" }
        val abbr = obj.optString("abbreviation")
            .takeIf { it.isNotBlank() && !it.equals("null", true) }
            ?: makeAbbr(fullName)
        return FootballTeam(
            id = if (id.isNotEmpty()) "$ID_PREFIX$id" else "",
            name = fullName,
            shortName = fullName,
            abbreviation = abbr.take(4).uppercase(Locale.US),
            logoUrl = "",
            score = scoreStr,
            colorHex = "334155"
        )
    }

    private fun parseMatchesArray(arr: JSONArray, fallbackLeagueSlug: String): List<FootballMatch> {
        val list = ArrayList<FootballMatch>(arr.length())
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val gameId = m.optString("game_id").takeIf { it.isNotBlank() && !it.equals("null", true) } ?: continue
            val apiLeague = m.optString("league").lowercase(Locale.US).trim()
            val leagueSlug = LEAGUE_TO_SLUG[apiLeague] ?: fallbackLeagueSlug
            val leagueName = FootballEngine.LEAGUES.firstOrNull { it.slug == leagueSlug }?.name
                ?: apiLeague.uppercase(Locale.US).ifBlank { "Sepak Bola" }

            val dateStr = m.optString("date").takeIf { !it.equals("null", true) }.orEmpty()
            val timeStr = m.optString("time").takeIf { !it.equals("null", true) }.orEmpty()
            val kickoffMillis = parseKickoffMillis(dateStr, timeStr)

            val rawStatus = m.optString("status").trim()
            val statusLower = rawStatus.lowercase(Locale.US)
            val minute = m.optInt("match_minute", -1)
            val isPostponed = statusLower.contains("postponed") ||
                statusLower.contains("cancel") ||
                statusLower.contains("suspend")
            val isLive = statusLower == "in_progress" ||
                statusLower.contains("in progress") ||
                statusLower.contains("live") ||
                statusLower.contains("half")
            val isFinished = (statusLower == "final" ||
                statusLower.contains("finished") ||
                statusLower == "ft" ||
                statusLower == "complete") && !isPostponed

            val statusState = when {
                isLive -> "in"
                isFinished -> "post"
                else -> "pre"
            }
            val statusDetail = when {
                isLive && minute > 0 -> "$minute'"
                isLive -> rawStatus.ifBlank { "LIVE" }
                isFinished -> when (m.optString("decided_in").lowercase(Locale.US)) {
                    "penalties" -> "PEN"
                    "extra_time" -> "AET"
                    else -> "FT"
                }
                isPostponed -> rawStatus.ifBlank { "Postponed" }
                else -> "NS"
            }

            val scoreObj = m.optJSONObject("score")
            val homeScore = if ((isLive || isFinished) && scoreObj != null && !scoreObj.isNull("home")) {
                scoreObj.optInt("home", 0).toString()
            } else "-"
            val awayScore = if ((isLive || isFinished) && scoreObj != null && !scoreObj.isNull("away")) {
                scoreObj.optInt("away", 0).toString()
            } else "-"

            val venue = m.optString("venue").takeIf { !it.equals("null", true) }.orEmpty()
            val home = parseTeam(m.optJSONObject("home_team"), homeScore)
            val away = parseTeam(m.optJSONObject("away_team"), awayScore)
            val broadcasts = FootballEngine.resolveBroadcastChannels(leagueSlug, emptyList())

            list.add(
                FootballMatch(
                    id = "$ID_PREFIX$gameId",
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

    suspend fun fetchMatches(
        leagueSlug: String,
        dateIso: String? = null,
        status: String? = null,
        onlyLeagues: List<String>? = null
    ): Result<List<FootballMatch>> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.success(emptyList())
        runCatching {
            val targetLeagues = when {
                !onlyLeagues.isNullOrEmpty() -> onlyLeagues
                leagueSlug == FootballEngine.ALL_LEAGUES_SLUG -> CORE_MULTI_LEAGUES
                else -> listOfNotNull(SLUG_TO_LEAGUE[leagueSlug])
            }
            if (targetLeagues.isEmpty()) return@runCatching emptyList()

            coroutineScope {
                targetLeagues.map { apiLeague ->
                    async {
                        runCatching {
                            val params = buildList {
                                add("league=${URLEncoder.encode(apiLeague, "UTF-8")}")
                                if (!dateIso.isNullOrBlank()) {
                                    add("date=${URLEncoder.encode(dateIso, "UTF-8")}")
                                }
                                if (!status.isNullOrBlank()) {
                                    add("status=${URLEncoder.encode(status, "UTF-8")}")
                                }
                            }.joinToString("&")
                            val raw = httpGetString("soccermatches?$params")
                            val trimmed = raw.trim()
                            if (!trimmed.startsWith("[")) return@runCatching emptyList()
                            parseMatchesArray(
                                JSONArray(trimmed),
                                LEAGUE_TO_SLUG[apiLeague] ?: leagueSlug
                            )
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll().flatten()
            }
        }
    }

    suspend fun fetchLeagueStandings(leagueSlug: String): Result<LeagueStandingsTable> =
        withContext(Dispatchers.IO) {
            val apiLeague = SLUG_TO_LEAGUE[leagueSlug]
                ?: return@withContext Result.failure(IllegalArgumentException("Liga tidak tersedia di API-Ninjas"))
            if (!isConfigured) return@withContext Result.failure(IllegalStateException("API_NINJAS_API_KEY belum aktif"))
            runCatching {
                val raw = httpGetString("soccerstandings?league=${URLEncoder.encode(apiLeague, "UTF-8")}")
                val trimmed = raw.trim()
                val arr = if (trimmed.startsWith("[")) JSONArray(trimmed) else JSONArray()
                if (arr.length() == 0) error("Data klasemen API-Ninjas kosong")

                var seasonLabel = ""
                val rows = ArrayList<StandingRow>(arr.length())
                for (i in 0 until arr.length()) {
                    val r = arr.optJSONObject(i) ?: continue
                    if (seasonLabel.isEmpty()) {
                        seasonLabel = r.optString("season_label")
                            .takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
                    }
                    val teamObj = r.optJSONObject("team") ?: continue
                    val teamId = teamObj.optString("team_id").takeIf { !it.equals("null", true) }.orEmpty()
                    val teamName = teamObj.optString("name").ifBlank { "Klub" }
                    val abbr = teamObj.optString("abbreviation")
                        .takeIf { it.isNotBlank() && !it.equals("null", true) }
                        ?: makeAbbr(teamName)
                    val rank = r.optInt("league_rank", r.optInt("conference_rank", r.optInt("group_rank", i + 1)))
                    val played = r.optInt("games_played", 0)
                    val wins = r.optInt("wins", 0)
                    val draws = r.optInt("draws", 0)
                    val losses = r.optInt("losses", 0)
                    val gf = r.optInt("goals_for", 0)
                    val ga = r.optInt("goals_against", 0)
                    val gd = r.optInt("goal_difference", gf - ga)
                    val points = r.optInt("points", wins * 3 + draws)
                    val ppg = if (played > 0) points.toDouble() / played else 0.0
                    val qual = r.optString("qualification")
                        .takeIf { it.isNotBlank() && !it.equals("null", true) && !it.startsWith("{") }
                        .orEmpty()

                    rows.add(
                        StandingRow(
                            rank = rank,
                            teamName = teamName,
                            shortName = teamName,
                            logoUrl = "",
                            played = played,
                            wins = wins,
                            draws = draws,
                            losses = losses,
                            goalDiff = gd,
                            points = points,
                            zoneColorHex = "",
                            teamId = if (teamId.isNotEmpty()) "$ID_PREFIX$teamId" else "",
                            abbreviation = abbr.take(4).uppercase(Locale.US),
                            goalsFor = gf,
                            goalsAgainst = ga,
                            ppg = ppg,
                            noteDescription = qual
                        )
                    )
                }

                val leagueName = FootballEngine.LEAGUES.firstOrNull { it.slug == leagueSlug }?.name ?: leagueSlug
                LeagueStandingsTable(
                    leagueSlug = leagueSlug,
                    leagueName = leagueName,
                    seasonLabel = seasonLabel,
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
                val raw = httpGetString("soccermatches?game_id=${URLEncoder.encode(rawId, "UTF-8")}")
                val arr = JSONArray(raw.trim().ifBlank { "[]" })
                val obj = arr.optJSONObject(0)
                val venue = obj?.optString("venue")
                    ?.takeIf { it.isNotBlank() && !it.equals("null", true) }
                    ?: match.venue
                val periodEvents = ArrayList<MatchKeyEvent>()
                val periods = obj?.optJSONArray("period_scores")
                if (periods != null) {
                    for (i in 0 until periods.length()) {
                        val p = periods.optJSONObject(i) ?: continue
                        val label = p.optString("period").ifBlank { "Babak ${i + 1}" }
                        val hp = p.optInt("home", 0)
                        val ap = p.optInt("away", 0)
                        periodEvents.add(MatchKeyEvent(label, "other", "Skor $label: $hp - $ap", null))
                    }
                }
                FootballMatchDetail(
                    match = match,
                    venue = venue,
                    referee = "",
                    attendance = "",
                    events = periodEvents,
                    stats = emptyList(),
                    homeLineup = null,
                    awayLineup = null,
                    broadcasts = match.broadcasts,
                    h2h = null
                )
            }
        }
}
