package com.example.core.anime

enum class MalWatchStatus(val apiValue: String, val label: String) {
    WATCHING("watching", "Menonton"),
    COMPLETED("completed", "Selesai"),
    ON_HOLD("on_hold", "Tertunda"),
    DROPPED("dropped", "Drop"),
    PLAN_TO_WATCH("plan_to_watch", "Rencana");

    companion object {
        fun fromApiValue(raw: String?): MalWatchStatus? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.apiValue.equals(raw.trim(), ignoreCase = true) }
        }
    }
}

enum class MalDataSource(val label: String) {
    MAL_API("MyAnimeList API v2"),
    JIKAN("MAL Publik (Jikan v4)")
}

data class MalUserListStatus(
    val status: MalWatchStatus,
    val score: Int = 0,
    val numEpisodesWatched: Int = 0,
    val updatedAt: String? = null
)

data class MalAnimeItem(
    val id: Int,
    val title: String,
    val imageUrl: String?,
    val meanScore: Double? = null,
    val rank: Int? = null,
    val popularity: Int? = null,
    val numEpisodes: Int = 0,
    val mediaType: String? = null,
    val status: String? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
    val studios: List<String> = emptyList(),
    val seasonYear: Int? = null,
    val seasonName: String? = null,
    val myListStatus: MalUserListStatus? = null,
    val source: MalDataSource = MalDataSource.JIKAN
) {
    val malUrl: String
        get() = "https://myanimelist.net/anime/$id"

    val displayMediaType: String
        get() = when (mediaType?.lowercase()) {
            "tv" -> "TV"
            "movie" -> "Film"
            "ova" -> "OVA"
            "ona" -> "ONA"
            "special" -> "Spesial"
            "music" -> "Musik"
            "tv_special" -> "TV Spesial"
            else -> mediaType?.uppercase().orEmpty()
        }

    val displayAiringStatus: String
        get() = when (status?.lowercase()) {
            "currently_airing", "currently airing" -> "Sedang Tayang"
            "finished_airing", "finished airing" -> "Tamat"
            "not_yet_aired", "not yet aired" -> "Segera Tayang"
            else -> status.orEmpty()
        }
}

data class MalUserStats(
    val numWatching: Int = 0,
    val numCompleted: Int = 0,
    val numOnHold: Int = 0,
    val numDropped: Int = 0,
    val numPlanToWatch: Int = 0,
    val numItems: Int = 0,
    val meanScore: Double = 0.0,
    val numDaysWatched: Double = 0.0
)

data class MalSession(
    val accessToken: String = "",
    val refreshToken: String = "",
    val expiresAtEpochSec: Long = 0L,
    val userId: Int = 0,
    val username: String = "",
    val avatarUrl: String = "",
    val stats: MalUserStats = MalUserStats()
) {
    val isLoggedIn: Boolean
        get() = accessToken.isNotBlank() && refreshToken.isNotBlank()

    fun isExpired(nowEpochSec: Long = System.currentTimeMillis() / 1000L): Boolean {
        return expiresAtEpochSec <= nowEpochSec + 60L
    }
}

data class MalPendingOAuth(
    val state: String = "",
    val codeVerifier: String = "",
    val createdAtEpochSec: Long = 0L
)
