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
        "id,title,main_picture,mean,rank,popularity,num_episodes,media_type,status,synopsis,genres,studios,start_season,my_list_status"
    private const val TIMEOUT_MS = 14_000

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

    suspend fun fetchTopAnime(
        accessToken: String? = null,
        limit: Int = 25
    ): Result<List<MalAnimeItem>> = withContext(Dispatchers.IO) {
        val safeLimit = limit.coerceIn(1, 50)
        val clientId = MalAuthManager.configuredClientId()
        if (accessToken != null || clientId != null) {
            val malRes = runCatching {
                val url = "$MAL_BASE/anime/ranking?ranking_type=all&limit=$safeLimit&fields=$MAL_FIELDS"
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
            val json = requestJson("$JIKAN_BASE/top/anime?limit=$safeLimit", method = "GET")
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
            val json = requestJson("$JIKAN_BASE/seasons/now?limit=$safeLimit", method = "GET")
            parseJikanListResponse(json)
        }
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
        val listStatusJson = overrideListStatus ?: node.optJSONObject("my_list_status")
        val mean = if (node.has("mean") && !node.isNull("mean")) node.optDouble("mean") else null
        val rank = if (node.has("rank") && !node.isNull("rank")) node.optInt("rank") else null
        val pop = if (node.has("popularity") && !node.isNull("popularity")) node.optInt("popularity") else null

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
            myListStatus = listStatusJson?.let { parseMalListStatus(it) },
            source = MalDataSource.MAL_API
        )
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
        val year = if (node.has("year") && !node.isNull("year")) node.optInt("year").takeIf { it > 0 } else null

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
            myListStatus = null,
            source = MalDataSource.JIKAN
        )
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
                val msg = runCatching {
                    JSONObject(body).optString("message").ifBlank { JSONObject(body).optString("error") }
                }.getOrNull()
                throw IllegalStateException(
                    msg?.takeIf { it.isNotBlank() } ?: "Gagal memuat data anime ($code)."
                )
            }
            JSONObject(body)
        } finally {
            conn.disconnect()
        }
    }
}
