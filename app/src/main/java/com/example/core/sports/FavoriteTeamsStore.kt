package com.example.core.sports

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

data class FavoriteTeam(
    val key: String,
    val name: String,
    val shortName: String,
    val logoUrl: String = "",
    val leagueSlug: String = ""
)

/**
 * Persisted store for user favorite football clubs and automatic kick-off reminder preference.
 * Uses normalized team keys so clubs match seamlessly across FootballData.io, API-Ninjas,
 * and Highlightly providers.
 */
object FavoriteTeamsStore {
    private const val PREFS_NAME = "harmoni_favorite_teams"
    private const val KEY_FAVORITES_JSON = "favorites_json"
    private const val KEY_AUTO_NOTIFY = "auto_notify_enabled"

    private val _favorites = MutableStateFlow<List<FavoriteTeam>>(emptyList())
    val favorites: StateFlow<List<FavoriteTeam>> = _favorites.asStateFlow()

    private val _autoNotifyEnabled = MutableStateFlow(true)
    val autoNotifyEnabled: StateFlow<Boolean> = _autoNotifyEnabled.asStateFlow()

    @Volatile
    private var loaded = false

    private val noiseTokens = setOf(
        "fc", "cf", "sc", "afc", "ac", "bc", "sv", "bv", "fk", "sk",
        "club", "de", "la", "el", "the", "calcio", "as", "ss", "us", "rc"
    )

    private val aliases: Map<String, String> = mapOf(
        "mancity" to "manchestercity",
        "manutd" to "manchesterunited",
        "manunited" to "manchesterunited",
        "spurs" to "tottenhamhotspur",
        "tottenham" to "tottenhamhotspur",
        "psg" to "parissaintgermain",
        "inter" to "intermilan",
        "internazionale" to "intermilan",
        "barca" to "barcelona",
        "bayern" to "bayernmunich",
        "bayernmunchen" to "bayernmunich",
        "bvb" to "borussiadortmund",
        "dortmund" to "borussiadortmund",
        "atleti" to "atleticomadrid",
        "atletico" to "atleticomadrid",
        "milan" to "acmilan",
        "juve" to "juventus",
        "persib" to "persibbandung",
        "persija" to "persijajakarta",
        "persebaya" to "persebayasurabaya",
        "arema" to "aremafc",
        "baliunited" to "baliunited",
        "psm" to "psmmakassar",
        "borneo" to "borneofc",
        "maduraunited" to "maduraunited"
    )

    val POPULAR_TEAMS: List<FavoriteTeam> = listOf(
        FavoriteTeam(normalizeKey("Persib Bandung"), "Persib Bandung", "Persib", "", "idn.1"),
        FavoriteTeam(normalizeKey("Persija Jakarta"), "Persija Jakarta", "Persija", "", "idn.1"),
        FavoriteTeam(normalizeKey("Persebaya Surabaya"), "Persebaya Surabaya", "Persebaya", "", "idn.1"),
        FavoriteTeam(normalizeKey("Arema FC"), "Arema FC", "Arema", "", "idn.1"),
        FavoriteTeam(normalizeKey("Bali United"), "Bali United", "Bali Utd", "", "idn.1"),
        FavoriteTeam(normalizeKey("PSM Makassar"), "PSM Makassar", "PSM", "", "idn.1"),
        FavoriteTeam(normalizeKey("Borneo FC"), "Borneo FC Samarinda", "Borneo", "", "idn.1"),
        FavoriteTeam(normalizeKey("Madura United"), "Madura United", "Madura Utd", "", "idn.1"),
        FavoriteTeam(normalizeKey("Arsenal"), "Arsenal FC", "Arsenal", "", "eng.1"),
        FavoriteTeam(normalizeKey("Liverpool"), "Liverpool FC", "Liverpool", "", "eng.1"),
        FavoriteTeam(normalizeKey("Manchester City"), "Manchester City", "Man City", "", "eng.1"),
        FavoriteTeam(normalizeKey("Manchester United"), "Manchester United", "Man United", "", "eng.1"),
        FavoriteTeam(normalizeKey("Chelsea"), "Chelsea FC", "Chelsea", "", "eng.1"),
        FavoriteTeam(normalizeKey("Tottenham"), "Tottenham Hotspur", "Tottenham", "", "eng.1"),
        FavoriteTeam(normalizeKey("Real Madrid"), "Real Madrid CF", "Real Madrid", "", "esp.1"),
        FavoriteTeam(normalizeKey("Barcelona"), "FC Barcelona", "Barcelona", "", "esp.1"),
        FavoriteTeam(normalizeKey("Atletico Madrid"), "Atletico Madrid", "Atletico", "", "esp.1"),
        FavoriteTeam(normalizeKey("Bayern Munich"), "Bayern Munich", "Bayern", "", "ger.1"),
        FavoriteTeam(normalizeKey("Borussia Dortmund"), "Borussia Dortmund", "Dortmund", "", "ger.1"),
        FavoriteTeam(normalizeKey("Paris Saint-Germain"), "Paris Saint-Germain", "PSG", "", "fra.1"),
        FavoriteTeam(normalizeKey("Inter Milan"), "Inter Milan", "Inter", "", "ita.1"),
        FavoriteTeam(normalizeKey("AC Milan"), "AC Milan", "AC Milan", "", "ita.1"),
        FavoriteTeam(normalizeKey("Juventus"), "Juventus FC", "Juventus", "", "ita.1"),
        FavoriteTeam(normalizeKey("Napoli"), "SSC Napoli", "Napoli", "", "ita.1"),
        FavoriteTeam(normalizeKey("Ajax"), "AFC Ajax", "Ajax", "", "ned.1"),
        FavoriteTeam(normalizeKey("Benfica"), "SL Benfica", "Benfica", "", "por.1")
    )

    fun normalizeKey(rawName: String): String {
        val cleaned = rawName
            .lowercase(Locale.US)
            .replace("á", "a").replace("à", "a").replace("ä", "a").replace("ã", "a")
            .replace("é", "e").replace("è", "e").replace("ë", "e")
            .replace("í", "i").replace("ì", "i").replace("ï", "i")
            .replace("ó", "o").replace("ò", "o").replace("ö", "o").replace("õ", "o")
            .replace("ú", "u").replace("ù", "u").replace("ü", "u")
            .replace("ñ", "n").replace("ç", "c")
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .trim()
        val tokens = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() && it !in noiseTokens }
        val joined = if (tokens.isNotEmpty()) tokens.joinToString("") else cleaned.replace(" ", "")
        return aliases[joined] ?: joined
    }

    fun ensureLoaded(context: Context) {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    _autoNotifyEnabled.value = prefs.getBoolean(KEY_AUTO_NOTIFY, true)
                    val raw = prefs.getString(KEY_FAVORITES_JSON, null)
                    _favorites.value = parseFavorites(raw)
                    loaded = true
                }
            }
        }
    }

    private fun parseFavorites(raw: String?): List<FavoriteTeam> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val key = o.optString("key").trim()
                    val name = o.optString("name").trim()
                    if (key.isEmpty() || name.isEmpty()) continue
                    add(
                        FavoriteTeam(
                            key = key,
                            name = name,
                            shortName = o.optString("shortName").ifBlank { name },
                            logoUrl = o.optString("logoUrl"),
                            leagueSlug = o.optString("leagueSlug")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persist(context: Context, list: List<FavoriteTeam>) {
        val arr = JSONArray()
        list.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("key", t.key)
                    put("name", t.name)
                    put("shortName", t.shortName)
                    put("logoUrl", t.logoUrl)
                    put("leagueSlug", t.leagueSlug)
                }
            )
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FAVORITES_JSON, arr.toString())
            .apply()
    }

    /**
     * Toggles [team] as a favorite. Returns true if added, false if removed.
     */
    fun toggleFavorite(
        context: Context,
        name: String,
        shortName: String = name,
        logoUrl: String = "",
        leagueSlug: String = ""
    ): Boolean {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val key = normalizeKey(name.ifBlank { shortName })
        if (key.isEmpty()) return false
        val current = _favorites.value.toMutableList()
        val idx = current.indexOfFirst { it.key == key }
        return if (idx >= 0) {
            current.removeAt(idx)
            _favorites.value = current.toList()
            persist(appCtx, current)
            false
        } else {
            current.add(
                FavoriteTeam(
                    key = key,
                    name = name.ifBlank { shortName },
                    shortName = shortName.ifBlank { name },
                    logoUrl = logoUrl,
                    leagueSlug = leagueSlug
                )
            )
            _favorites.value = current.toList()
            persist(appCtx, current)
            true
        }
    }

    fun removeFavorite(context: Context, key: String) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        val updated = _favorites.value.filterNot { it.key == key }
        _favorites.value = updated
        persist(appCtx, updated)
    }

    fun setAutoNotifyEnabled(context: Context, enabled: Boolean) {
        val appCtx = context.applicationContext
        ensureLoaded(appCtx)
        _autoNotifyEnabled.value = enabled
        appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_AUTO_NOTIFY, enabled)
            .apply()
    }

    fun isTeamFavorite(teamName: String, list: List<FavoriteTeam> = _favorites.value): Boolean {
        if (list.isEmpty() || teamName.isBlank()) return false
        val key = normalizeKey(teamName)
        return list.any { fav ->
            fav.key == key ||
                (fav.key.length >= 5 && key.contains(fav.key)) ||
                (key.length >= 5 && fav.key.contains(key))
        }
    }

    fun matchesFavorite(match: FootballMatch, list: List<FavoriteTeam> = _favorites.value): Boolean {
        if (list.isEmpty()) return false
        return isTeamFavorite(match.home.name, list) ||
            isTeamFavorite(match.home.shortName, list) ||
            isTeamFavorite(match.away.name, list) ||
            isTeamFavorite(match.away.shortName, list)
    }
}
