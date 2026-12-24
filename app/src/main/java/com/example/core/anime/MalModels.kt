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

enum class MalAnimeRankingType(val apiValue: String, val label: String, val jikanFilter: String? = null, val jikanType: String? = null) {
    ALL("all", "Semua"),
    AIRING("airing", "Tayang", jikanFilter = "airing"),
    UPCOMING("upcoming", "Akan Datang", jikanFilter = "upcoming"),
    BY_POPULARITY("bypopularity", "Populer", jikanFilter = "bypopularity"),
    FAVORITE("favorite", "Favorit", jikanFilter = "favorite"),
    TV("tv", "TV", jikanType = "tv"),
    MOVIE("movie", "Film", jikanType = "movie")
}

enum class MalMangaRankingType(val apiValue: String, val label: String, val jikanFilter: String? = null, val jikanType: String? = null) {
    ALL("all", "Semua"),
    MANGA("manga", "Manga", jikanType = "manga"),
    MANHWA("manhwa", "Manhwa", jikanType = "manhwa"),
    LIGHT_NOVELS("lightnovels", "Light Novel", jikanType = "lightnovel"),
    BY_POPULARITY("bypopularity", "Populer", jikanFilter = "bypopularity"),
    FAVORITE("favorite", "Favorit", jikanFilter = "favorite")
}

enum class MalScheduleDay(val apiValue: String, val label: String, val shortLabel: String, val calendarDay: Int) {
    MONDAY("monday", "Senin", "Sen", java.util.Calendar.MONDAY),
    TUESDAY("tuesday", "Selasa", "Sel", java.util.Calendar.TUESDAY),
    WEDNESDAY("wednesday", "Rabu", "Rab", java.util.Calendar.WEDNESDAY),
    THURSDAY("thursday", "Kamis", "Kam", java.util.Calendar.THURSDAY),
    FRIDAY("friday", "Jumat", "Jum", java.util.Calendar.FRIDAY),
    SATURDAY("saturday", "Sabtu", "Sab", java.util.Calendar.SATURDAY),
    SUNDAY("sunday", "Minggu", "Min", java.util.Calendar.SUNDAY);

    companion object {
        fun today(calendar: java.util.Calendar = java.util.Calendar.getInstance()): MalScheduleDay {
            val dow = calendar.get(java.util.Calendar.DAY_OF_WEEK)
            return entries.firstOrNull { it.calendarDay == dow } ?: MONDAY
        }

        fun fromRawDay(raw: String?): MalScheduleDay? {
            if (raw.isNullOrBlank()) return null
            val cleaned = raw.trim().lowercase().removeSuffix("s")
            return entries.firstOrNull { it.apiValue == cleaned }
        }
    }
}

enum class MalMangaReadStatus(val apiValue: String, val label: String) {
    READING("reading", "Membaca"),
    COMPLETED("completed", "Selesai"),
    ON_HOLD("on_hold", "Tertunda"),
    DROPPED("dropped", "Drop"),
    PLAN_TO_READ("plan_to_read", "Rencana");

    companion object {
        fun fromApiValue(raw: String?): MalMangaReadStatus? {
            if (raw.isNullOrBlank()) return null
            return entries.firstOrNull { it.apiValue.equals(raw.trim(), ignoreCase = true) }
        }
    }
}

data class MalUserListStatus(
    val status: MalWatchStatus,
    val score: Int = 0,
    val numEpisodesWatched: Int = 0,
    val updatedAt: String? = null
)

data class MalMangaUserListStatus(
    val status: MalMangaReadStatus,
    val score: Int = 0,
    val numChaptersRead: Int = 0,
    val numVolumesRead: Int = 0,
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
    val broadcastDay: String? = null,
    val broadcastTime: String? = null,
    val rating: String? = null,
    val members: Int? = null,
    val scoredBy: Int? = null,
    val favorites: Int? = null,
    val sourceMaterial: String? = null,
    val duration: String? = null,
    val airedString: String? = null,
    val alternativeTitleEn: String? = null,
    val alternativeTitleJp: String? = null,
    val producers: List<String> = emptyList(),
    val licensors: List<String> = emptyList(),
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

    val displayBroadcast: String?
        get() {
            val dayLabel = MalScheduleDay.fromRawDay(broadcastDay)?.label
            val timeWib = broadcastTime?.let { MalEngine.formatJstToWib(it) }
            val parts = listOfNotNull(dayLabel, timeWib ?: broadcastTime?.takeIf { it.isNotBlank() }?.let { "$it JST" })
            return parts.takeIf { it.isNotEmpty() }?.joinToString(" • ")
        }

    val displayRating: String?
        get() {
            val raw = rating?.trim()?.takeIf { it.isNotBlank() } ?: return null
            return when (raw.lowercase()) {
                "g" -> "G (Semua Umur)"
                "pg" -> "PG (Anak-anak)"
                "pg_13" -> "PG-13 (Remaja 13+)"
                "r" -> "R-17+ (Kekerasan)"
                "r+" -> "R+ (Dewasa Ringan)"
                "rx" -> "Rx (Dewasa)"
                else -> raw
            }
        }

    val displaySource: String?
        get() {
            val raw = sourceMaterial?.trim()?.takeIf { it.isNotBlank() } ?: return null
            return when (raw.lowercase()) {
                "manga" -> "Manga"
                "light_novel", "light novel" -> "Light Novel"
                "web_manga", "web manga" -> "Web Manga"
                "web_novel", "web novel" -> "Web Novel"
                "novel" -> "Novel"
                "original" -> "Original"
                "visual_novel", "visual novel" -> "Visual Novel"
                "game" -> "Game"
                "card_game", "card game" -> "Card Game"
                "4_koma_manga", "4-koma manga" -> "4-Koma Manga"
                "music" -> "Musik"
                "book" -> "Buku"
                "mixed_media", "mixed media" -> "Mixed Media"
                "other" -> "Lainnya"
                else -> raw.replace("_", " ").replaceFirstChar { it.uppercase() }
            }
        }

    companion object {
        fun formatCount(n: Int): String {
            return java.text.NumberFormat.getIntegerInstance(java.util.Locale("id", "ID")).format(n)
        }
    }
}

data class MalMangaItem(
    val id: Int,
    val title: String,
    val imageUrl: String?,
    val meanScore: Double? = null,
    val rank: Int? = null,
    val popularity: Int? = null,
    val numChapters: Int = 0,
    val numVolumes: Int = 0,
    val mediaType: String? = null,
    val status: String? = null,
    val synopsis: String? = null,
    val genres: List<String> = emptyList(),
    val authors: List<String> = emptyList(),
    val myListStatus: MalMangaUserListStatus? = null,
    val source: MalDataSource = MalDataSource.JIKAN
) {
    val malUrl: String
        get() = "https://myanimelist.net/manga/$id"

    val displayMediaType: String
        get() = when (mediaType?.lowercase()) {
            "manga" -> "Manga"
            "novel" -> "Novel"
            "light_novel", "lightnovel" -> "Light Novel"
            "one_shot", "oneshot" -> "One-shot"
            "doujinshi" -> "Doujinshi"
            "manhwa" -> "Manhwa"
            "manhua" -> "Manhua"
            else -> mediaType?.replace("_", " ")?.replaceFirstChar { it.uppercase() }.orEmpty()
        }

    val displayPublishingStatus: String
        get() = when (status?.lowercase()) {
            "currently_publishing", "publishing" -> "Sedang Terbit"
            "finished" -> "Tamat"
            "not_yet_published" -> "Belum Terbit"
            "on_hiatus", "on hiatus" -> "Hiatus"
            "discontinued" -> "Dihentikan"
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
    val createdAtEpochSec: Long = 0L,
    val useRedirectUri: Boolean = true
)
