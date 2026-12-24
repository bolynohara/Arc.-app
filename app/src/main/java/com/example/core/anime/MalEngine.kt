package com.example.core.anime

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Calendar

data class MalProfileResult(
    val userId: Int,
    val username: String,
    val avatarUrl: String,
    val stats: MalUserStats
)

object MalEngine {
    private const val MAL_BASE = "https://api.myanimelist.net/v2"
    private const val JIKAN_BASE = "https://api.jikan.moe/v4"
    private const val MAL_FIELDS =
        "id,title,main_picture,alternative_titles,mean,rank,popularity,num_list_users,num_scoring_users,num_episodes,media_type,status,rating,source,average_episode_duration,start_date,end_date,synopsis,genres,studios,start_season,broadcast,my_list_status"
    private const val MAL_MANGA_FIELDS =
        "id,title,main_picture,mean,rank,popularity,num_chapters,num_volumes,media_type,status,synopsis,genres,authors{first_name,last_name},my_list_status"
    private const val TIMEOUT_MS = 14_000
    private const val SCHEDULE_CACHE_TTL_MS = 15 * 60 * 1000L

    @Volatile
    private var cachedMalSeasonKey: String = ""
    @Volatile
    private var cachedMalSeasonAtMs: Long = 0L
    @Volatile
    private var cachedMalSeasonItems: List<MalAnimeItem> = emptyList()

    @Volatile
    private var cachedJikanSeasonAtMs: Long = 0L
    @Volatile
    private var cachedJikanSeasonItems: List<MalAnimeItem> = emptyList()

    fun currentSeason(calendar: Calendar = Calendar.getInstance()): Pair<Int, String> {
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) // 0..11
        val season = when (month) {
            in 0..2 -> "winter"
            in 3..5 -> "spring"
            in 6..8 -> "summer"
            else -> "fall"
        }
        return year to season
    }

    fun seasonDisplayName(season: String): String = when (season.lowercase()) {
        "winter" -> "Musim Dingin"
        "spring" -> "Musim Semi"
        "summer" -> "Musim Panas"
        "fall" -> "Musim Gugur"
        else -> season.replaceFirstChar { it.uppercase() }
    }

    fun nextSeason(calendar: Calendar = Calendar.getInstance()): Pair<Int, String> {
        val (year, season) = currentSeason(calendar)
        return when (season) {
            "winter" -> year to "spring"
            "spring" -> year to "summer"
            "summer" -> year to "fall"
            else -> (year + 1) to "winter"
        }
    }

    fun formatJstToWib(rawTime: String): String? {
        val trimmed = rawTime.trim()
        val match = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(trimmed) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        val wibHour = (hour - 2 + 24) % 24
        val prefix = if (hour < 2) " (H-1)" else ""
        return String.format(java.util.Locale.US, "%02d:%02d WIB%s", wibHour, minute, prefix)
    }

    suspend fun fetchTopAnime(
        accessToken: String? = null,
        limit: Int = 25,
        rankingType: MalAnimeRankingType = MalAnimeRankingType.ALL
    ): Result<List<MalAnimeItem>> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(1, 50)
        val clientId = MalAuthManager.configuredClientId()
        if (accessToken != null || clientId != null) {
            val malRes = runCatching {
                val url = "$MAL_BASE/anime/ranking?ranking_type=${rankingType.apiValue}&limit=$safeLimit&fields=$MAL_FIELDS"
                val json = requestJson(
                    url = url,
                    method = "GET",
                    accessToken = accessToken,
                    clientId = clientId
                )
                parseMalListResponse(json)
            }
            if (malRes.isSuccess) return@withContext malRes
        }
        runCatching {
            val queryParams = buildList {
                add("limit=$safeLimit")
                add("sfw=true")
                rankingType.jikanFilter?.let { add("filter=$it") }
                rankingType.jikanType?.let { add("type=$it") }
            }.joinToString("&")
            val json = requestJson("$JIKAN_BASE/top/anime?$queryParams", method = "GET")
            parseJikanListResponse(json)
        }
    }

    suspend fun fetchSeasonalAnime(
        accessToken: String? = null,
        limit: Int = 25
    ): Result<List<MalAnimeItem>> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(1, 50)
        val (year, season) = currentSeason()
        val clientId = MalAuthManager.configuredClientId()
        if (accessToken != null || clientId != null) {
            val malRes = runCatching {
                val url = "$MAL_BASE/anime/season/$year/$season?sort=anime_num_list_users&limit=$safeLimit&fields=$MAL_FIELDS"
                val json = requestJson(
                    url = url,
                    method = "GET",
                    accessToken = accessToken,
                    clientId = clientId
                )
                parseMalListResponse(json)
            }
            if (malRes.isSuccess) return@withContext malRes
        }
        runCatching {
            val json = requestJson("$JIKAN_BASE/seasons/now?limit=$safeLimit&sfw=true", method = "GET")
            parseJikanListResponse(json)
        }
    }

    suspend fun fetchUpcomingAnime(
        accessToken: String? = null,
        limit: Int = 25
    ): Result<List<MalAnimeItem>> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(1, 50)
        val (nextYear, nextSeasonName) = nextSeason()
        val clientId = MalAuthManager.configuredClientId()
        if (accessToken != null || clientId != null) {
            val malRes = runCatching {
                val url = "$MAL_BASE/anime/season/$nextYear/$nextSeasonName?sort=anime_num_list_users&limit=$safeLimit&fields=$MAL_FIELDS"
                val json = requestJson(
                    url = url,
                    method = "GET",
                    accessToken = accessToken,
                    clientId = clientId
                )
                parseMalListResponse(json)
            }
            if (malRes.isSuccess && malRes.getOrNull().orEmpty().isNotEmpty()) {
                return@withContext malRes
            }
        }
        runCatching {
            val json = requestJson("$JIKAN_BASE/seasons/upcoming?limit=$safeLimit&sfw=true", method = "GET")
            parseJikanListResponse(json)
        }
    }

    internal fun filterAndSortScheduleForDay(
        items: List<MalAnimeItem>,
        day: MalScheduleDay,
        allowMissingBroadcastDay: Boolean
    ): List<MalAnimeItem> {
        return items
            .distinctBy { it.id }
            .filter { item ->
                val rawDay = MalScheduleDay.fromRawDay(item.broadcastDay)
                when {
                    rawDay != null -> rawDay == day
                    else -> allowMissingBroadcastDay
                }
            }
            .sortedWith(
                compareBy<MalAnimeItem> { normalizeBroadcastSortKey(it.broadcastTime) }
                    .thenBy { it.popularity ?: Int.MAX_VALUE }
                    .thenByDescending { it.meanScore ?: 0.0 }
            )
    }

    private fun normalizeBroadcastSortKey(rawTime: String?): String {
        val trimmed = rawTime?.trim().orEmpty()
        val match = Regex("""^(\d{1,2}):(\d{2})$""").matchEntire(trimmed) ?: return "99:99"
        val h = match.groupValues[1].toIntOrNull()?.coerceIn(0, 23) ?: return "99:99"
        val m = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: return "99:99"
        return String.format(java.util.Locale.US, "%02d:%02d", h, m)
    }

    suspend fun fetchWeeklySchedule(
        day: MalScheduleDay,
        accessToken: String? = null,
        limit: Int = 25,
        forceRefresh: Boolean = false
    ): Result<List<MalAnimeItem>> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(1, 25)
        val nowMs = System.currentTimeMillis()
        val (year, season) = currentSeason()
        val seasonKey = "$year-$season"

        // 1. Primary when MAL credentials/token exist: query MAL season calendar (exact match with MyAnimeList website)
        val clientId = MalAuthManager.configuredClientId()
        if (accessToken != null || clientId != null) {
            val malSeasonList = if (!forceRefresh &&
                cachedMalSeasonKey == seasonKey &&
                cachedMalSeasonItems.isNotEmpty() &&
                (nowMs - cachedMalSeasonAtMs) < SCHEDULE_CACHE_TTL_MS
            ) {
                Result.success(cachedMalSeasonItems)
            } else {
                runCatching {
                    val url = "$MAL_BASE/anime/season/$year/$season?sort=anime_num_list_users&limit=100&fields=$MAL_FIELDS"
                    val json = requestJson(
                        url = url,
                        method = "GET",
                        accessToken = accessToken,
                        clientId = clientId
                    )
                    parseMalListResponse(json).also { fetched ->
                        if (fetched.isNotEmpty()) {
                            cachedMalSeasonKey = seasonKey
                            cachedMalSeasonAtMs = nowMs
                            cachedMalSeasonItems = fetched
                        }
                    }
                }
            }
            val matchedMal = malSeasonList.getOrNull()
                ?.let { filterAndSortScheduleForDay(it, day, allowMissingBroadcastDay = false) }
            if (!matchedMal.isNullOrEmpty()) {
                return@withContext Result.success(matchedMal.take(safeLimit))
            }
        }

        // 2. Query Jikan v4 weekly schedule filtered by JST day, then enforce calendar day match
        val jikanRes = runCatching {
            val json = requestJson(
                "$JIKAN_BASE/schedules?filter=${day.apiValue}&limit=$safeLimit&sfw=true",
                method = "GET"
            )
            val parsed = parseJikanListResponse(json)
            val strict = filterAndSortScheduleForDay(parsed, day, allowMissingBroadcastDay = false)
            strict.ifEmpty {
                filterAndSortScheduleForDay(parsed, day, allowMissingBroadcastDay = true)
            }
        }
        val jikanItems = jikanRes.getOrNull()
        if (!jikanItems.isNullOrEmpty()) {
            return@withContext Result.success(jikanItems.take(safeLimit))
        }

        // 3. Fallback: fetch current airing season pages from Jikan v4 (cached) & match broadcast.day strictly
        val seasonFallback = if (!forceRefresh &&
            cachedJikanSeasonItems.isNotEmpty() &&
            (nowMs - cachedJikanSeasonAtMs) < SCHEDULE_CACHE_TTL_MS
        ) {
            Result.success(cachedJikanSeasonItems)
        } else {
            runCatching {
                val combined = ArrayList<MalAnimeItem>()
                for (page in 1..2) {
                    val json = requestJson(
                        "$JIKAN_BASE/seasons/now?limit=25&page=$page&sfw=true",
                        method = "GET"
                    )
                    val pageItems = parseJikanListResponse(json)
                    if (pageItems.isEmpty()) break
                    combined.addAll(pageItems)
                }
                combined.distinctBy { it.id }.also { fetched ->
                    if (fetched.isNotEmpty()) {
                        cachedJikanSeasonAtMs = nowMs
                        cachedJikanSeasonItems = fetched
                    }
                }
            }
        }
        val matchedSeason = seasonFallback.getOrNull()
            ?.let { filterAndSortScheduleForDay(it, day, allowMissingBroadcastDay = false) }
        if (!matchedSeason.isNullOrEmpty()) {
            return@withContext Result.success(matchedSeason.take(safeLimit))
        }

        if (jikanRes.isSuccess) Result.success(emptyList()) else jikanRes
    }

    suspend fun searchAnime(
        query: String,
        accessToken: String? = null,
        limit: Int = 25
    ): Result<List<MalAnimeItem>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
        val safeLimit = limit.coerceIn(1, 40)
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val clientId = MalAuthManager.configuredClientId()
        if (accessToken != null || clientId != null) {
            val malRes = runCatching {
                val url = "$MAL_BASE/anime?q=$encoded&limit=$safeLimit&fields=$MAL_FIELDS"
                val json = requestJson(
                    url = url,
                    method = "GET",
                    accessToken = accessToken,
                    clientId = clientId
                )
                parseMalListResponse(json)
            }
            if (malRes.isSuccess) return@withContext malRes
        }
        runCatching {
            val json = requestJson("$JIKAN_BASE/anime?q=$encoded&limit=$safeLimit&sfw=true", method = "GET")
            parseJikanListResponse(json)
        }
    }

    suspend fun fetchAnimeDetail(
        animeId: Int,
        accessToken: String? = null
    ): Result<MalAnimeItem> = withContext(Dispatchers.IO) {
        val clientId = MalAuthManager.configuredClientId()
        if (accessToken != null || clientId != null) {
            val malRes = runCatching {
                val url = "$MAL_BASE/anime/$animeId?fields=$MAL_FIELDS"
                val json = requestJson(
                    url = url,
                    method = "GET",
                    accessToken = accessToken,
                    clientId = clientId
                )
                parseMalAnimeNode(json)
            }
            if (malRes.isSuccess) return@withContext malRes
        }
        runCatching {
            val json = requestJson("$JIKAN_BASE/anime/$animeId", method = "GET")
            parseJikanAnimeNode(json.getJSONObject("data"))
        }
    }

    suspend fun fetchMyProfile(accessToken: String): Result<MalProfileResult> =
        withContext(Dispatchers.IO) {
            runCatching {
                val json = requestJson(
                    url = "$MAL_BASE/users/@me?fields=anime_statistics",
                    method = "GET",
                    accessToken = accessToken
                )
                parseMalProfile(json)
            }
        }

    suspend fun fetchMyAnimeList(
        accessToken: String,
        statusFilter: MalWatchStatus? = null,
        limit: Int = 100
    ): Result<List<MalAnimeItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeLimit = limit.coerceIn(1, 200)
            val statusParam = statusFilter?.let { "&status=${it.apiValue}" }.orEmpty()
            val url =
                "$MAL_BASE/users/@me/animelist?fields=$MAL_FIELDS&sort=list_updated_at&limit=$safeLimit$statusParam"
            val json = requestJson(
                url = url,
                method = "GET",
                accessToken = accessToken
            )
            parseMalListResponse(json)
        }
    }

    suspend fun updateMyListStatus(
        accessToken: String,
        animeId: Int,
        status: MalWatchStatus,
        score: Int? = null,
        numEpisodesWatched: Int? = null
    ): Result<MalUserListStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val form = linkedMapOf("status" to status.apiValue)
            if (score != null) {
                form["score"] = score.coerceIn(0, 10).toString()
            }
            if (numEpisodesWatched != null) {
                form["num_watched_episodes"] = numEpisodesWatched.coerceAtLeast(0).toString()
            }
            val body = form.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, StandardCharsets.UTF_8.name())}=" +
                    URLEncoder.encode(v, StandardCharsets.UTF_8.name())
            }
            // MAL API v2 officially supports PUT (universally compatible with HttpURLConnection)
            val json = requestJson(
                url = "$MAL_BASE/anime/$animeId/my_list_status",
                method = "PUT",
                accessToken = accessToken,
                formBody = body
            )
            parseMalListStatus(json)
                ?: MalUserListStatus(
                    status = status,
                    score = score ?: 0,
                    numEpisodesWatched = numEpisodesWatched ?: 0
                )
        }
    }

    suspend fun deleteMyListStatus(
        accessToken: String,
        animeId: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("$MAL_BASE/anime/$animeId/my_list_status").openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299 && code != 404) {
                    throw IllegalStateException("Gagal menghapus anime dari list ($code).")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    // ---- Manga API (MAL API v2 + Jikan v4 fallback) ----

    suspend fun fetchTopManga(
        rankingType: MalMangaRankingType = MalMangaRankingType.ALL,
        accessToken: String? = null,
        limit: Int = 25
    ): Result<List<MalMangaItem>> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(1, 50)
        val clientId = MalAuthManager.configuredClientId()
        if (accessToken != null || clientId != null) {
            val malRes = runCatching {
                val url = "$MAL_BASE/manga/ranking?ranking_type=${rankingType.apiValue}&limit=$safeLimit&fields=$MAL_MANGA_FIELDS"
                val json = requestJson(
                    url = url,
                    method = "GET",
                    accessToken = accessToken,
                    clientId = clientId
                )
                parseMalMangaListResponse(json)
            }
            if (malRes.isSuccess) return@withContext malRes
        }
        runCatching {
            val queryParams = buildList {
                add("limit=$safeLimit")
                rankingType.jikanFilter?.let { add("filter=$it") }
                rankingType.jikanType?.let { add("type=$it") }
            }.joinToString("&")
            val json = requestJson("$JIKAN_BASE/top/manga?$queryParams", method = "GET")
            parseJikanMangaListResponse(json)
        }
    }

    suspend fun searchManga(
        query: String,
        accessToken: String? = null,
        limit: Int = 25
    ): Result<List<MalMangaItem>> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext Result.success(emptyList())
        val safeLimit = limit.coerceIn(1, 40)
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
        val clientId = MalAuthManager.configuredClientId()
        if (accessToken != null || clientId != null) {
            val malRes = runCatching {
                val url = "$MAL_BASE/manga?q=$encoded&limit=$safeLimit&fields=$MAL_MANGA_FIELDS"
                val json = requestJson(
                    url = url,
                    method = "GET",
                    accessToken = accessToken,
                    clientId = clientId
                )
                parseMalMangaListResponse(json)
            }
            if (malRes.isSuccess) return@withContext malRes
        }
        runCatching {
            val json = requestJson("$JIKAN_BASE/manga?q=$encoded&limit=$safeLimit&sfw=true", method = "GET")
            parseJikanMangaListResponse(json)
        }
    }

    suspend fun fetchMangaDetail(
        mangaId: Int,
        accessToken: String? = null
    ): Result<MalMangaItem> = withContext(Dispatchers.IO) {
        val clientId = MalAuthManager.configuredClientId()
        if (accessToken != null || clientId != null) {
            val malRes = runCatching {
                val url = "$MAL_BASE/manga/$mangaId?fields=$MAL_MANGA_FIELDS"
                val json = requestJson(
                    url = url,
                    method = "GET",
                    accessToken = accessToken,
                    clientId = clientId
                )
                parseMalMangaNode(json)
            }
            if (malRes.isSuccess) return@withContext malRes
        }
        runCatching {
            val json = requestJson("$JIKAN_BASE/manga/$mangaId", method = "GET")
            parseJikanMangaNode(json.getJSONObject("data"))
        }
    }

    suspend fun fetchMyMangaList(
        accessToken: String,
        statusFilter: MalMangaReadStatus? = null,
        limit: Int = 100
    ): Result<List<MalMangaItem>> = withContext(Dispatchers.IO) {
        runCatching {
            val safeLimit = limit.coerceIn(1, 200)
            val statusParam = statusFilter?.let { "&status=${it.apiValue}" }.orEmpty()
            val url =
                "$MAL_BASE/users/@me/mangalist?fields=$MAL_MANGA_FIELDS&sort=list_updated_at&limit=$safeLimit$statusParam"
            val json = requestJson(
                url = url,
                method = "GET",
                accessToken = accessToken
            )
            parseMalMangaListResponse(json)
        }
    }

    suspend fun updateMyMangaListStatus(
        accessToken: String,
        mangaId: Int,
        status: MalMangaReadStatus,
        score: Int? = null,
        numChaptersRead: Int? = null,
        numVolumesRead: Int? = null
    ): Result<MalMangaUserListStatus> = withContext(Dispatchers.IO) {
        runCatching {
            val form = linkedMapOf("status" to status.apiValue)
            if (score != null) form["score"] = score.coerceIn(0, 10).toString()
            if (numChaptersRead != null) form["num_chapters_read"] = numChaptersRead.coerceAtLeast(0).toString()
            if (numVolumesRead != null) form["num_volumes_read"] = numVolumesRead.coerceAtLeast(0).toString()
            val body = form.entries.joinToString("&") { (k, v) ->
                "${URLEncoder.encode(k, StandardCharsets.UTF_8.name())}=" +
                    URLEncoder.encode(v, StandardCharsets.UTF_8.name())
            }
            val json = requestJson(
                url = "$MAL_BASE/manga/$mangaId/my_list_status",
                method = "PUT",
                accessToken = accessToken,
                formBody = body
            )
            parseMalMangaListStatus(json)
                ?: MalMangaUserListStatus(
                    status = status,
                    score = score ?: 0,
                    numChaptersRead = numChaptersRead ?: 0,
                    numVolumesRead = numVolumesRead ?: 0
                )
        }
    }

    suspend fun deleteMyMangaListStatus(
        accessToken: String,
        mangaId: Int
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val conn = (URL("$MAL_BASE/manga/$mangaId/my_list_status").openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Authorization", "Bearer $accessToken")
                setRequestProperty("Accept", "application/json")
            }
            try {
                val code = conn.responseCode
                if (code !in 200..299 && code != 404) {
                    throw IllegalStateException("Gagal menghapus manga dari list ($code).")
                }
            } finally {
                conn.disconnect()
            }
        }
    }

    internal fun parseMalListResponse(json: JSONObject): List<MalAnimeItem> {
        val data = json.optJSONArray("data") ?: return emptyList()
        val result = ArrayList<MalAnimeItem>(data.length())
        for (i in 0 until data.length()) {
            val wrapper = data.optJSONObject(i) ?: continue
            val node = wrapper.optJSONObject("node") ?: continue
            val outerListStatus = wrapper.optJSONObject("list_status")
            result.add(parseMalAnimeNode(node, outerListStatus))
        }
        return result
    }

    internal fun parseMalAnimeNode(
        node: JSONObject,
        overrideListStatus: JSONObject? = null
    ): MalAnimeItem {
        val pic = node.optJSONObject("main_picture")
        val imageUrl = pic?.optString("large")?.takeIf { it.isNotBlank() }
            ?: pic?.optString("medium")?.takeIf { it.isNotBlank() }
        val genres = parseNamedArray(node.optJSONArray("genres"))
        val studios = parseNamedArray(node.optJSONArray("studios"))
        val startSeason = node.optJSONObject("start_season")
        val broadcast = node.optJSONObject("broadcast")
        val listStatusJson = overrideListStatus ?: node.optJSONObject("my_list_status")
        val mean = if (node.has("mean") && !node.isNull("mean")) node.optDouble("mean") else null
        val rank = if (node.has("rank") && !node.isNull("rank")) node.optInt("rank") else null
        val pop = if (node.has("popularity") && !node.isNull("popularity")) node.optInt("popularity") else null
        val members = if (node.has("num_list_users") && !node.isNull("num_list_users")) {
            node.optInt("num_list_users").takeIf { it > 0 }
        } else null
        val scoredBy = if (node.has("num_scoring_users") && !node.isNull("num_scoring_users")) {
            node.optInt("num_scoring_users").takeIf { it > 0 }
        } else null
        val avgSec = if (node.has("average_episode_duration") && !node.isNull("average_episode_duration")) {
            node.optInt("average_episode_duration")
        } else 0
        val duration = formatDurationSeconds(avgSec)
        val startDate = node.optString("start_date").takeIf { it.isNotBlank() }
        val endDate = node.optString("end_date").takeIf { it.isNotBlank() }
        val airedString = when {
            startDate != null && endDate != null -> "$startDate s/d $endDate"
            startDate != null -> "$startDate s/d ?"
            else -> null
        }
        val altTitles = node.optJSONObject("alternative_titles")
        val altEn = altTitles?.optString("en")?.takeIf { it.isNotBlank() }
        val altJp = altTitles?.optString("ja")?.takeIf { it.isNotBlank() }

        return MalAnimeItem(
            id = node.optInt("id"),
            title = node.optString("title", "Tanpa Judul"),
            imageUrl = imageUrl,
            meanScore = mean,
            rank = rank,
            popularity = pop,
            numEpisodes = node.optInt("num_episodes", 0),
            mediaType = node.optString("media_type").takeIf { it.isNotBlank() },
            status = node.optString("status").takeIf { it.isNotBlank() },
            synopsis = node.optString("synopsis").takeIf { it.isNotBlank() },
            genres = genres,
            studios = studios,
            seasonYear = startSeason?.optInt("year")?.takeIf { it > 0 },
            seasonName = startSeason?.optString("season")?.takeIf { it.isNotBlank() },
            broadcastDay = broadcast?.optString("day_of_the_week")?.takeIf { it.isNotBlank() },
            broadcastTime = broadcast?.optString("start_time")?.takeIf { it.isNotBlank() },
            rating = node.optString("rating").takeIf { it.isNotBlank() },
            members = members,
            scoredBy = scoredBy,
            favorites = null,
            sourceMaterial = node.optString("source").takeIf { it.isNotBlank() },
            duration = duration,
            airedString = airedString,
            alternativeTitleEn = altEn,
            alternativeTitleJp = altJp,
            myListStatus = listStatusJson?.let { parseMalListStatus(it) },
            source = MalDataSource.MAL_API
        )
    }

    private fun formatDurationSeconds(seconds: Int): String? {
        if (seconds <= 0) return null
        val totalMinutes = seconds / 60
        return if (totalMinutes >= 60) {
            val h = totalMinutes / 60
            val m = totalMinutes % 60
            if (m > 0) "$h jam $m mnt" else "$h jam"
        } else if (totalMinutes > 0) {
            "$totalMinutes mnt/ep"
        } else {
            "$seconds dtk/ep"
        }
    }

    internal fun parseMalListStatus(json: JSONObject): MalUserListStatus? {
        val status = MalWatchStatus.fromApiValue(json.optString("status")) ?: return null
        return MalUserListStatus(
            status = status,
            score = json.optInt("score", 0),
            numEpisodesWatched = json.optInt("num_episodes_watched", 0),
            updatedAt = json.optString("updated_at").takeIf { it.isNotBlank() }
        )
    }

    internal fun parseMalProfile(json: JSONObject): MalProfileResult {
        val statsJson = json.optJSONObject("anime_statistics")
        val stats = if (statsJson != null) {
            MalUserStats(
                numWatching = statsJson.optInt("num_items_watching", 0),
                numCompleted = statsJson.optInt("num_items_completed", 0),
                numOnHold = statsJson.optInt("num_items_on_hold", 0),
                numDropped = statsJson.optInt("num_items_dropped", 0),
                numPlanToWatch = statsJson.optInt("num_items_plan_to_watch", 0),
                numItems = statsJson.optInt("num_items", 0),
                meanScore = statsJson.optDouble("mean_score", 0.0),
                numDaysWatched = statsJson.optDouble("num_days_watched", 0.0)
            )
        } else {
            MalUserStats()
        }
        return MalProfileResult(
            userId = json.optInt("id", 0),
            username = json.optString("name", ""),
            avatarUrl = json.optString("picture", ""),
            stats = stats
        )
    }

    internal fun parseJikanListResponse(json: JSONObject): List<MalAnimeItem> {
        val data = json.optJSONArray("data") ?: return emptyList()
        val result = ArrayList<MalAnimeItem>(data.length())
        for (i in 0 until data.length()) {
            val node = data.optJSONObject(i) ?: continue
            result.add(parseJikanAnimeNode(node))
        }
        return result
    }

    internal fun parseJikanAnimeNode(node: JSONObject): MalAnimeItem {
        val images = node.optJSONObject("images")
        val jpg = images?.optJSONObject("jpg")
        val imageUrl = jpg?.optString("large_image_url")?.takeIf { it.isNotBlank() }
            ?: jpg?.optString("image_url")?.takeIf { it.isNotBlank() }
        val genres = parseNamedArray(node.optJSONArray("genres"))
        val studios = parseNamedArray(node.optJSONArray("studios"))
        val score = if (node.has("score") && !node.isNull("score")) node.optDouble("score") else null
        val rank = if (node.has("rank") && !node.isNull("rank")) node.optInt("rank") else null
        val pop = if (node.has("popularity") && !node.isNull("popularity")) node.optInt("popularity") else null
        val members = if (node.has("members") && !node.isNull("members")) node.optInt("members").takeIf { it > 0 } else null
        val scoredBy = if (node.has("scored_by") && !node.isNull("scored_by")) node.optInt("scored_by").takeIf { it > 0 } else null
        val favorites = if (node.has("favorites") && !node.isNull("favorites")) node.optInt("favorites").takeIf { it > 0 } else null
        val year = if (node.has("year") && !node.isNull("year")) node.optInt("year").takeIf { it > 0 } else null
        val broadcast = node.optJSONObject("broadcast")
        val broadcastDay = broadcast?.optString("day")?.takeIf { it.isNotBlank() }
        val broadcastTime = broadcast?.optString("time")?.takeIf { it.isNotBlank() }
        val airedObj = node.optJSONObject("aired")
        val airedString = airedObj?.optString("string")?.takeIf { it.isNotBlank() && !it.equals("Unknown", true) }
        val producers = parseNamedArray(node.optJSONArray("producers"))
        val licensors = parseNamedArray(node.optJSONArray("licensors"))

        return MalAnimeItem(
            id = node.optInt("mal_id"),
            title = node.optString("title", "Tanpa Judul"),
            imageUrl = imageUrl,
            meanScore = score,
            rank = rank,
            popularity = pop,
            numEpisodes = if (node.isNull("episodes")) 0 else node.optInt("episodes", 0),
            mediaType = node.optString("type").takeIf { it.isNotBlank() },
            status = node.optString("status").takeIf { it.isNotBlank() },
            synopsis = node.optString("synopsis").takeIf { it.isNotBlank() },
            genres = genres,
            studios = studios,
            seasonYear = year,
            seasonName = node.optString("season").takeIf { it.isNotBlank() },
            broadcastDay = broadcastDay,
            broadcastTime = broadcastTime,
            rating = node.optString("rating").takeIf { it.isNotBlank() },
            members = members,
            scoredBy = scoredBy,
            favorites = favorites,
            sourceMaterial = node.optString("source").takeIf { it.isNotBlank() },
            duration = node.optString("duration").takeIf { it.isNotBlank() && !it.equals("Unknown", true) },
            airedString = airedString,
            alternativeTitleEn = node.optString("title_english").takeIf { it.isNotBlank() },
            alternativeTitleJp = node.optString("title_japanese").takeIf { it.isNotBlank() },
            producers = producers,
            licensors = licensors,
            myListStatus = null,
            source = MalDataSource.JIKAN
        )
    }

    internal fun parseMalMangaListResponse(json: JSONObject): List<MalMangaItem> {
        val data = json.optJSONArray("data") ?: return emptyList()
        val result = ArrayList<MalMangaItem>(data.length())
        for (i in 0 until data.length()) {
            val wrapper = data.optJSONObject(i) ?: continue
            val node = wrapper.optJSONObject("node") ?: continue
            val outerListStatus = wrapper.optJSONObject("list_status")
            result.add(parseMalMangaNode(node, outerListStatus))
        }
        return result
    }

    internal fun parseMalMangaNode(
        node: JSONObject,
        overrideListStatus: JSONObject? = null
    ): MalMangaItem {
        val pic = node.optJSONObject("main_picture")
        val imageUrl = pic?.optString("large")?.takeIf { it.isNotBlank() }
            ?: pic?.optString("medium")?.takeIf { it.isNotBlank() }
        val genres = parseNamedArray(node.optJSONArray("genres"))
        val authors = parseMalAuthorsArray(node.optJSONArray("authors"))
        val listStatusJson = overrideListStatus ?: node.optJSONObject("my_list_status")
        val mean = if (node.has("mean") && !node.isNull("mean")) node.optDouble("mean") else null
        val rank = if (node.has("rank") && !node.isNull("rank")) node.optInt("rank") else null
        val pop = if (node.has("popularity") && !node.isNull("popularity")) node.optInt("popularity") else null

        return MalMangaItem(
            id = node.optInt("id"),
            title = node.optString("title", "Tanpa Judul"),
            imageUrl = imageUrl,
            meanScore = mean,
            rank = rank,
            popularity = pop,
            numChapters = node.optInt("num_chapters", 0),
            numVolumes = node.optInt("num_volumes", 0),
            mediaType = node.optString("media_type").takeIf { it.isNotBlank() },
            status = node.optString("status").takeIf { it.isNotBlank() },
            synopsis = node.optString("synopsis").takeIf { it.isNotBlank() },
            genres = genres,
            authors = authors,
            myListStatus = listStatusJson?.let { parseMalMangaListStatus(it) },
            source = MalDataSource.MAL_API
        )
    }

    internal fun parseMalMangaListStatus(json: JSONObject): MalMangaUserListStatus? {
        val status = MalMangaReadStatus.fromApiValue(json.optString("status")) ?: return null
        return MalMangaUserListStatus(
            status = status,
            score = json.optInt("score", 0),
            numChaptersRead = json.optInt("num_chapters_read", 0),
            numVolumesRead = json.optInt("num_volumes_read", 0),
            updatedAt = json.optString("updated_at").takeIf { it.isNotBlank() }
        )
    }

    internal fun parseJikanMangaListResponse(json: JSONObject): List<MalMangaItem> {
        val data = json.optJSONArray("data") ?: return emptyList()
        val result = ArrayList<MalMangaItem>(data.length())
        for (i in 0 until data.length()) {
            val node = data.optJSONObject(i) ?: continue
            result.add(parseJikanMangaNode(node))
        }
        return result
    }

    internal fun parseJikanMangaNode(node: JSONObject): MalMangaItem {
        val images = node.optJSONObject("images")
        val jpg = images?.optJSONObject("jpg")
        val imageUrl = jpg?.optString("large_image_url")?.takeIf { it.isNotBlank() }
            ?: jpg?.optString("image_url")?.takeIf { it.isNotBlank() }
        val genres = parseNamedArray(node.optJSONArray("genres"))
        val authors = parseNamedArray(node.optJSONArray("authors"))
        val score = if (node.has("score") && !node.isNull("score")) node.optDouble("score") else null
        val rank = if (node.has("rank") && !node.isNull("rank")) node.optInt("rank") else null
        val pop = if (node.has("popularity") && !node.isNull("popularity")) node.optInt("popularity") else null

        return MalMangaItem(
            id = node.optInt("mal_id"),
            title = node.optString("title", "Tanpa Judul"),
            imageUrl = imageUrl,
            meanScore = score,
            rank = rank,
            popularity = pop,
            numChapters = if (node.isNull("chapters")) 0 else node.optInt("chapters", 0),
            numVolumes = if (node.isNull("volumes")) 0 else node.optInt("volumes", 0),
            mediaType = node.optString("type").takeIf { it.isNotBlank() },
            status = node.optString("status").takeIf { it.isNotBlank() },
            synopsis = node.optString("synopsis").takeIf { it.isNotBlank() },
            genres = genres,
            authors = authors,
            myListStatus = null,
            source = MalDataSource.JIKAN
        )
    }

    private fun parseMalAuthorsArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val node = arr.optJSONObject(i)?.optJSONObject("node") ?: continue
            val first = node.optString("first_name").trim()
            val last = node.optString("last_name").trim()
            val fullName = listOf(first, last).filter { it.isNotEmpty() }.joinToString(" ")
            if (fullName.isNotEmpty()) list.add(fullName)
        }
        return list
    }

    private fun parseNamedArray(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val list = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val name = arr.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() }
            if (name != null) list.add(name)
        }
        return list
    }

    private fun requestJson(
        url: String,
        method: String,
        accessToken: String? = null,
        clientId: String? = null,
        formBody: String? = null
    ): JSONObject {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            if (!accessToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $accessToken")
            } else if (!clientId.isNullOrBlank()) {
                setRequestProperty("X-MAL-CLIENT-ID", clientId)
            }
            if (formBody != null) {
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            }
        }
        return try {
            if (formBody != null) {
                OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { it.write(formBody) }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.let {
                BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).use { r -> r.readText() }
            }.orEmpty()
            if (code !in 200..299) {
                if (code == 429) {
                    throw IllegalStateException("Terlalu banyak permintaan ke server publik MAL (429). Coba lagi sebentar.")
                }
                val msg = runCatching {
                    JSONObject(body).optString("message").ifBlank { JSONObject(body).optString("error") }
                }.getOrNull()
                throw IllegalStateException(
                    msg?.takeIf { it.isNotBlank() } ?: "Gagal memuat data MyAnimeList ($code)."
                )
            }
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}
