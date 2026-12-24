package com.example.core.sports

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * REST client for `https://footballdata.io/api/v1/` authenticated via
 * `BuildConfig.FOOTBALLDATA_API_KEY` (configured in AI Studio Secrets panel).
 * Gracefully returns empty results whenever the key is missing or still set to its placeholder.
 */
object FootballDataIoClient {

    private const val BASE_URL = "https://footballdata.io/api/v1"
    private const val PLACEHOLDER_KEY = "MY_FOOTBALLDATA_API_KEY"
    const val ID_PREFIX = "fd_"

    val LEAGUE_ID_TO_SLUG: Map<Int, String> = mapOf(
        15 to "eng.1",
        10 to "esp.1",
        45 to "uefa.champions",
        46 to "uefa.europa"
    )

    val SLUG_TO_LEAGUE_ID: Map<String, Int> = mapOf(
        "eng.1" to 15,
        "esp.1" to 10,
        "uefa.champions" to 45,
        "uefa.europa" to 46
    )

    private fun resolveApiKey(): String {
        val raw = BuildConfig.FOOTBALLDATA_API_KEY.trim()
        return if (raw.isNotEmpty() && raw != PLACEHOLDER_KEY) raw else ""
    }

    val isConfigured: Boolean
        get() = resolveApiKey().isNotEmpty()

    private fun httpGetString(path: String, timeoutMs: Int = 10_000): String {
        val apiKey = resolveApiKey()
        if (apiKey.isEmpty()) throw IllegalStateException("FOOTBALLDATA_API_KEY belum dikonfigurasi")
        val conn = (URL("$BASE_URL/$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("Authorization", "Bearer $apiKey")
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

    private fun parseTeam(obj: JSONObject?, scoreStr: String): FootballTeam {
        if (obj == null) return FootballTeam("", "Tim", "Tim", "TIM", "", scoreStr, "334155")
        val id = obj.optInt("team_id", 0)
        val fullName = obj.optString("team_name").ifBlank { "Tim" }
        val shortName = obj.optString("team_name_clean")
            .takeIf { it.isNotBlank() && !it.equals("null", true) }
            ?: fullName
        val logo = obj.optString("team_logo").takeIf { !it.equals("null", true) }.orEmpty()
        return FootballTeam(
            id = if (id > 0) "$ID_PREFIX$id" else "",
            name = fullName,
            shortName = shortName,
            abbreviation = makeAbbr(shortName),
            logoUrl = logo,
            score = scoreStr,
            colorHex = "334155"
        )
    }

    private fun parseMatchesArray(arr: JSONArray?): List<FootballMatch> {
        if (arr == null) return emptyList()
        val list = ArrayList<FootballMatch>(arr.length())
        for (i in 0 until arr.length()) {
            val m = arr.optJSONObject(i) ?: continue
            val matchId = m.optLong("match_id", 0L)
            if (matchId <= 0L) continue

            val leagueObj = m.optJSONObject("league")
            val leagueId = leagueObj?.optInt("league_id", 0) ?: 0
            val leagueSlug = LEAGUE_ID_TO_SLUG[leagueId] ?: "fd.$leagueId"
            val leagueName = leagueObj?.optString("competition_name")
                ?.takeIf { it.isNotBlank() && !it.equals("null", true) }
                ?: leagueObj?.optString("name")?.takeIf { it.isNotBlank() }
                ?: FootballEngine.LEAGUES.firstOrNull { it.slug == leagueSlug }?.name
                ?: "Sepak Bola"

            val dateUnix = m.optLong("date_unix", 0L)
            val kickoffMillis = if (dateUnix > 0L) dateUnix * 1000L else 0L

            val statusRaw = m.optString("status").lowercase(Locale.US)
            val statusLoc = m.optString("status_localized").trim()
            val minute = m.opt("minute")?.toString()?.takeIf { it.isNotBlank() && it != "null" }.orEmpty()
            val isPostponed = statusLoc.contains("postponed", true) ||
                statusLoc.contains("cancel", true) ||
                statusRaw.contains("postponed") ||
                statusRaw.contains("cancel")
            val isLive = statusRaw == "live" || statusRaw == "in_play" || statusRaw == "inplay" ||
                statusLoc.equals("Live", true) || statusLoc.contains("Half", true)
            val isFinished = (statusRaw == "complete" || statusRaw == "finished" || statusRaw == "ft") && !isPostponed

            val statusState = when {
                isLive -> "in"
                isFinished -> "post"
                else -> "pre"
            }
            val statusDetail = when {
                isLive && minute.isNotBlank() -> if (minute.endsWith("'")) minute else "$minute'"
                isLive && statusLoc.equals("Half Time", true) -> "HT"
                isLive -> statusLoc.ifBlank { "LIVE" }
                isFinished -> "FT"
                isPostponed -> statusLoc.ifBlank { "Postponed" }
                else -> "NS"
            }

            val scoreObj = m.optJSONObject("score")
            val homeScore = if (isLive || isFinished) {
                scoreObj?.optInt("home", 0)?.toString() ?: "-"
            } else "-"
            val awayScore = if (isLive || isFinished) {
                scoreObj?.optInt("away", 0)?.toString() ?: "-"
            } else "-"

            val venue = m.optJSONObject("venue")?.optString("stadium_name")
                ?.takeIf { !it.equals("null", true) }.orEmpty()
            val home = parseTeam(m.optJSONObject("home_team"), homeScore)
            val away = parseTeam(m.optJSONObject("away_team"), awayScore)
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

    private suspend fun fetchFixturesEndpoint(path: String): Result<List<FootballMatch>> =
        withContext(Dispatchers.IO) {
            if (!isConfigured) return@withContext Result.success(emptyList())
            runCatching {
                val root = JSONObject(httpGetString(path))
                val matches = root.optJSONObject("data")?.optJSONArray("matches")
                parseMatchesArray(matches)
            }
        }

    suspend fun fetchTodayMatches(): Result<List<FootballMatch>> = fetchFixturesEndpoint("fixtures/today")
    suspend fun fetchLiveMatches(): Result<List<FootballMatch>> = fetchFixturesEndpoint("fixtures/live")
    suspend fun fetchUpcomingMatches(): Result<List<FootballMatch>> = fetchFixturesEndpoint("fixtures/upcoming")
    suspend fun fetchRecentResults(): Result<List<FootballMatch>> = fetchFixturesEndpoint("fixtures/results")

    suspend fun fetchLeagueStandings(leagueSlug: String): Result<LeagueStandingsTable> =
        withContext(Dispatchers.IO) {
            val leagueId = SLUG_TO_LEAGUE_ID[leagueSlug]
                ?: return@withContext Result.failure(IllegalArgumentException("Liga tidak tersedia di footballdata.io"))
            if (!isConfigured) return@withContext Result.failure(IllegalStateException("API key belum aktif"))
            runCatching {
                val root = JSONObject(httpGetString("leagues/$leagueId/standings"))
                val data = root.optJSONObject("data") ?: error("Data klasemen kosong")
                val leagueObj = data.optJSONObject("league")
                val leagueName = leagueObj?.optString("league_name")
                    ?.takeIf { it.isNotBlank() } ?: leagueSlug
                val seasonYear = data.optJSONObject("season")?.optInt("year", 0) ?: 0
                val seasonLabel = if (seasonYear > 100000) {
                    val s = seasonYear.toString()
                    if (s.length == 8) "${s.substring(0, 4)}/${s.substring(4, 8)}" else s
                } else ""
                val standingsArr = data.optJSONArray("standings") ?: JSONArray()
                val totalTeams = standingsArr.length()
                val rows = ArrayList<StandingRow>(totalTeams)

                for (i in 0 until totalTeams) {
                    val r = standingsArr.optJSONObject(i) ?: continue
                    val teamObj = r.optJSONObject("team") ?: continue
                    val recObj = r.optJSONObject("record") ?: JSONObject()
                    val goalsObj = r.optJSONObject("goals") ?: JSONObject()
                    val rank = r.optInt("position", i + 1)
                    val teamId = teamObj.optInt("team_id", 0)
                    val teamName = teamObj.optString("team_name").ifBlank { "Klub" }
                    val shortName = teamObj.optString("team_name_clean")
                        .takeIf { it.isNotBlank() && !it.equals("null", true) } ?: teamName
                    val logo = teamObj.optString("team_logo").takeIf { !it.equals("null", true) }.orEmpty()
                    val played = recObj.optInt("matches_played", 0)
                    val wins = recObj.optInt("wins", 0)
                    val draws = recObj.optInt("draws", 0)
                    val losses = recObj.optInt("losses", 0)
                    val points = recObj.optInt("points", wins * 3 + draws)
                    val rawPpg = recObj.optDouble("points_per_game", 0.0)
                    val ppg = if (rawPpg > 0.0) rawPpg else if (played > 0) points.toDouble() / played else 0.0
                    val gf = goalsObj.optInt("for", 0)
                    val ga = goalsObj.optInt("against", 0)
                    val gd = goalsObj.optInt("difference", gf - ga)

                    rows.add(
                        StandingRow(
                            rank = rank,
                            teamName = teamName,
                            shortName = shortName,
                            logoUrl = logo,
                            played = played,
                            wins = wins,
                            draws = draws,
                            losses = losses,
                            goalDiff = gd,
                            points = points,
                            zoneColorHex = "",
                            teamId = "$ID_PREFIX$teamId",
                            abbreviation = makeAbbr(shortName),
                            goalsFor = gf,
                            goalsAgainst = ga,
                            ppg = ppg
                        )
                    )
                }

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
                val root = JSONObject(httpGetString("matches/$rawId"))
                val data = root.optJSONObject("data") ?: JSONObject()
                val venue = data.optJSONObject("venue")?.optString("stadium_name")
                    ?.takeIf { !it.equals("null", true) && it.isNotBlank() } ?: match.venue

                val statsList = ArrayList<MatchStatRow>()
                val statsObj = data.optJSONObject("stats")
                fun addStatPair(label: String, h: Double, a: Double, suffix: String = "", decimals: Int = 0) {
                    val sum = h + a
                    if (sum <= 0.0) return
                    val hStr = if (decimals > 0) "%.${decimals}f%s".format(Locale.US, h, suffix) else "${h.toInt()}$suffix"
                    val aStr = if (decimals > 0) "%.${decimals}f%s".format(Locale.US, a, suffix) else "${a.toInt()}$suffix"
                    statsList.add(MatchStatRow(label, hStr, aStr, (h / sum).toFloat()))
                }
                if (statsObj != null) {
                    statsObj.optJSONObject("possession")?.let {
                        addStatPair("Penguasaan Bola", it.optDouble("home", 0.0), it.optDouble("away", 0.0), "%")
                    }
                    statsObj.optJSONObject("shots")?.let {
                        addStatPair("Total Tembakan", it.optDouble("home_total", 0.0), it.optDouble("away_total", 0.0))
                        addStatPair("Tembakan Tepat Sasaran", it.optDouble("home_on_target", 0.0), it.optDouble("away_on_target", 0.0))
                    }
                    statsObj.optJSONObject("corners")?.let {
                        addStatPair("Tendangan Sudut", it.optDouble("home", 0.0), it.optDouble("away", 0.0))
                    }
                    statsObj.optJSONObject("fouls")?.let {
                        addStatPair("Pelanggaran", it.optDouble("home", 0.0), it.optDouble("away", 0.0))
                    }
                    statsObj.optJSONObject("offsides")?.let {
                        addStatPair("Offside", it.optDouble("home", 0.0), it.optDouble("away", 0.0))
                    }
                    statsObj.optJSONObject("cards")?.let {
                        addStatPair("Kartu Kuning", it.optDouble("home_yellow", 0.0), it.optDouble("away_yellow", 0.0))
                        addStatPair("Kartu Merah", it.optDouble("home_red", 0.0), it.optDouble("away_red", 0.0))
                    }
                }
                data.optJSONObject("xg")?.let {
                    addStatPair("Expected Goals (xG)", it.optDouble("home", 0.0), it.optDouble("away", 0.0), decimals = 2)
                }

                FootballMatchDetail(
                    match = match,
                    venue = venue,
                    referee = "",
                    attendance = "",
                    events = emptyList(),
                    stats = statsList,
                    homeLineup = null,
                    awayLineup = null,
                    broadcasts = match.broadcasts,
                    h2h = null
                )
            }
        }
}
