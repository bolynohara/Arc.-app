package com.example.core.sports

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * REST client for TheSportsDB API v2 (`https://www.thesportsdb.com/api/v2/json/livescore/soccer`)
 * authenticated via the `X-API-KEY` header using `BuildConfig.THESPORTSDB_API_KEY`
 * (configured in the AI Studio Secrets panel).
 *
 * Note: TheSportsDB v2 livescore endpoints require a Premium API key (the public free key `123`
 * returns HTTP 400 "Invalid Premium API key").
 */
object TheSportsDbClient {

    private const val BASE_URL = "https://www.thesportsdb.com/api/v2/json"
    private const val PLACEHOLDER_KEY = "MY_THESPORTSDB_API_KEY"
    const val ID_PREFIX = "tsdb_"
    private const val MAX_REDIRECTS = 5

    val LEAGUE_ID_TO_SLUG: Map<String, String> = mapOf(
        "4328" to "eng.1",
        "4335" to "esp.1",
        "4332" to "ita.1",
        "4331" to "ger.1",
        "4334" to "fra.1",
        "4480" to "uefa.champions",
        "4481" to "uefa.europa",
        "5071" to "uefa.europa.conf",
        "4337" to "ned.1",
        "4344" to "por.1",
        "4346" to "usa.1",
        "4790" to "idn.1"
    )

    val SLUG_TO_LEAGUE_ID: Map<String, String> = LEAGUE_ID_TO_SLUG.entries
        .associate { (id, slug) -> slug to id }

    private fun resolveApiKey(): String {
        val raw = BuildConfig.THESPORTSDB_API_KEY.trim()
        return if (raw.isNotEmpty() && raw != PLACEHOLDER_KEY) raw else ""
    }

    val isConfigured: Boolean
        get() = resolveApiKey().isNotEmpty()

    private fun httpGetString(path: String, timeoutMs: Int = 10_000): String {
        val apiKey = resolveApiKey()
        if (apiKey.isEmpty()) {
            throw IllegalStateException("THESPORTSDB_API_KEY belum dikonfigurasi")
        }
        var currentUrl = "$BASE_URL/$path"
        var redirects = 0
        while (true) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                setRequestProperty("X-API-KEY", apiKey)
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
                if (code in 200..299) {
                    return conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                }
                val errBody = runCatching {
                    conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }.getOrDefault("")
                if (code == 400 || code == 401 || code == 403 ||
                    errBody.contains("Invalid Premium API key", ignoreCase = true) ||
                    errBody.contains("Invalid API key", ignoreCase = true)
                ) {
                    throw IllegalStateException(
                        "TheSportsDB v2 memerlukan API key Premium. Periksa THESPORTSDB_API_KEY di panel Secrets AI Studio."
                    )
                }
                throw IllegalStateException("TheSportsDB HTTP $code")
            } finally {
                conn.disconnect()
            }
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

    private fun resolveLeagueSlug(leagueId: String, leagueName: String): String {
        LEAGUE_ID_TO_SLUG[leagueId]?.let { return it }
        val lower = leagueName.lowercase(Locale.US)
        return when {
            lower.contains("english premier league") || lower == "premier league" -> "eng.1"
            lower.contains("liga 1") && lower.contains("indonesia") -> "idn.1"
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
            leagueId.isNotBlank() -> "tsdb.$leagueId"
            else -> FootballEngine.ALL_LEAGUES_SLUG
        }
    }

    private fun parseKickoffMillis(dateStr: String, timeStr: String, updatedStr: String): Long {
        val cleanDate = dateStr.trim().takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
        val cleanTime = timeStr.trim().takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
        val utc = TimeZone.getTimeZone("UTC")
        if (cleanDate.isNotEmpty() && cleanTime.isNotEmpty()) {
            val normalizedTime = if (cleanTime.length == 5) "$cleanTime:00" else cleanTime.take(8)
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = utc
                }.parse("$cleanDate $normalizedTime")?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        val cleanUpdated = updatedStr.trim().takeIf { it.isNotBlank() && !it.equals("null", true) }.orEmpty()
        if (cleanUpdated.isNotEmpty()) {
            val parsed = runCatching {
                SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                    timeZone = utc
                }.parse(cleanUpdated.take(19))?.time
            }.getOrNull()
            if (parsed != null && parsed > 0L) return parsed
        }
        return 0L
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

    private fun parseMatchesArray(arr: JSONArray?): List<FootballMatch> {
        if (arr == null) return emptyList()
        val list = ArrayList<FootballMatch>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val sport = cleanString(obj, "strSport")
            if (sport.isNotEmpty() && !sport.equals("Soccer", ignoreCase = true) && !sport.equals("Football", ignoreCase = true)) {
                continue
            }
            val eventId = cleanString(obj, "idEvent", "idLiveScore")
            if (eventId.isEmpty()) continue

            val leagueId = cleanString(obj, "idLeague")
            val rawLeagueName = cleanString(obj, "strLeague")
            val leagueSlug = resolveLeagueSlug(leagueId, rawLeagueName)
            val leagueName = rawLeagueName.ifBlank {
                FootballEngine.LEAGUES.firstOrNull { it.slug == leagueSlug }?.name ?: "Sepak Bola"
            }

            val dateEvent = cleanString(obj, "dateEvent")
            val timeEvent = cleanString(obj, "strEventTime", "strTime")
            val updated = cleanString(obj, "updated")
            val kickoffMillis = parseKickoffMillis(dateEvent, timeEvent, updated)

            val rawProgress = cleanString(obj, "strProgress", "strStatus")
            val lowerProgress = rawProgress.lowercase(Locale.US)
            val isPostponed = lowerProgress.contains("postponed") ||
                lowerProgress.contains("cancel") ||
                lowerProgress == "pst" ||
                lowerProgress == "canc"
            val isFinished = !isPostponed && (
                lowerProgress == "ft" ||
                    lowerProgress == "aet" ||
                    lowerProgress == "pen" ||
                    lowerProgress.contains("finished") ||
                    lowerProgress.contains("match finished")
                )
            val isLive = !isPostponed && !isFinished && (
                lowerProgress == "ht" ||
                    lowerProgress == "1h" ||
                    lowerProgress == "2h" ||
                    lowerProgress == "et" ||
                    lowerProgress == "live" ||
                    lowerProgress.contains("half") ||
                    lowerProgress.contains("'") ||
                    rawProgress.toIntOrNull() != null
                )

            val statusState = when {
                isLive -> "in"
                isFinished -> "post"
                else -> "pre"
            }
            val statusDetail = when {
                isLive && rawProgress.toIntOrNull() != null -> "$rawProgress'"
                isLive -> rawProgress.ifBlank { "LIVE" }
                isFinished -> rawProgress.uppercase(Locale.US).ifBlank { "FT" }
                isPostponed -> rawProgress.ifBlank { "Postponed" }
                else -> "NS"
            }

            val homeName = cleanString(obj, "strHomeTeam").ifBlank { "Tim" }
            val awayName = cleanString(obj, "strAwayTeam").ifBlank { "Tim" }
            val homeId = cleanString(obj, "idHomeTeam")
            val awayId = cleanString(obj, "idAwayTeam")
            val homeBadge = cleanString(obj, "strHomeTeamBadge")
            val awayBadge = cleanString(obj, "strAwayTeamBadge")
            val homeScore = if (isLive || isFinished) cleanScore(obj, "intHomeScore") else "-"
            val awayScore = if (isLive || isFinished) cleanScore(obj, "intAwayScore") else "-"
            val venue = cleanString(obj, "strVenue")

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

            list.add(
                FootballMatch(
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
            )
        }
        return list
    }

    /**
     * Fetches live soccer matches from `GET /api/v2/json/livescore/soccer`.
     * Filters by [leagueSlug] when not [FootballEngine.ALL_LEAGUES_SLUG].
     */
    suspend fun fetchLiveMatches(
        leagueSlug: String = FootballEngine.ALL_LEAGUES_SLUG
    ): Result<List<FootballMatch>> = withContext(Dispatchers.IO) {
        if (!isConfigured) return@withContext Result.success(emptyList())
        runCatching {
            val raw = httpGetString("livescore/soccer")
            val root = JSONObject(raw)
            val arr = root.optJSONArray("livescore") ?: root.optJSONArray("events")
            val parsed = parseMatchesArray(arr)
            if (leagueSlug == FootballEngine.ALL_LEAGUES_SLUG) {
                parsed
            } else {
                parsed.filter { it.leagueSlug == leagueSlug }
            }
        }
    }
}
