package com.example.core.sports

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class StatLeaderEntry(
    val rank: Int,
    val playerName: String,
    val teamName: String,
    val teamLogoUrl: String,
    val headshotUrl: String,
    val valueText: String,
    val numericValue: Double,
    val subtitle: String
)

data class StatLeaderCategory(
    val key: String,
    val title: String,
    val shortTitle: String,
    val unitLabel: String,
    val entries: List<StatLeaderEntry>,
    val isTeamStat: Boolean = false
)

data class LeagueStatsBundle(
    val leagueSlug: String,
    val playerCategories: List<StatLeaderCategory>,
    val teamCategories: List<StatLeaderCategory>
)

/**
 * Computes real team league statistics (Best Attack, Best Defense, Goal Difference, Most Wins)
 * directly from standings fetched via `FOOTBALLDATA_API_KEY` and `API_NINJAS_API_KEY`.
 */
object FootballStatsEngine {

    private fun buildTeamCategoriesFromRows(rows: List<StandingRow>): List<StatLeaderCategory> {
        if (rows.isEmpty()) return emptyList()

        fun buildCat(
            key: String,
            title: String,
            shortTitle: String,
            unit: String,
            sorted: List<StandingRow>,
            valueSelector: (StandingRow) -> Int,
            formatVal: (Int) -> String = { it.toString() },
            subSelector: (StandingRow) -> String
        ): StatLeaderCategory {
            val entries = sorted.take(8).mapIndexed { idx, r ->
                val v = valueSelector(r)
                StatLeaderEntry(
                    rank = idx + 1,
                    playerName = r.shortName.ifBlank { r.teamName },
                    teamName = "${r.played} laga • ${r.points} poin",
                    teamLogoUrl = r.logoUrl,
                    headshotUrl = "",
                    valueText = formatVal(v),
                    numericValue = v.toDouble(),
                    subtitle = subSelector(r)
                )
            }
            return StatLeaderCategory(
                key = key,
                title = title,
                shortTitle = shortTitle,
                unitLabel = unit,
                entries = entries,
                isTeamStat = true
            )
        }

        val attack = buildCat(
            key = "team_goals_for",
            title = "Serangan Terbaik",
            shortTitle = "Gol Tim",
            unit = "Gol",
            sorted = rows.sortedWith(compareByDescending<StandingRow> { it.goalsFor }.thenByDescending { it.points }),
            valueSelector = { it.goalsFor },
            subSelector = { r ->
                val avg = if (r.played > 0) r.goalsFor.toFloat() / r.played else 0f
                "Rata-rata ${String.format(Locale.US, "%.2f", avg)} gol/laga"
            }
        )

        val defense = buildCat(
            key = "team_goals_against",
            title = "Pertahanan Terbaik",
            shortTitle = "Defensif",
            unit = "Kebobolan",
            sorted = rows.sortedWith(compareBy<StandingRow> { it.goalsAgainst }.thenByDescending { it.played }),
            valueSelector = { it.goalsAgainst },
            subSelector = { r ->
                val avg = if (r.played > 0) r.goalsAgainst.toFloat() / r.played else 0f
                "Rata-rata ${String.format(Locale.US, "%.2f", avg)} kebobolan/laga"
            }
        )

        val gd = buildCat(
            key = "team_goal_diff",
            title = "Selisih Gol Terbaik",
            shortTitle = "Selisih Gol",
            unit = "SG",
            sorted = rows.sortedByDescending { it.goalDiff },
            valueSelector = { it.goalDiff },
            formatVal = { if (it > 0) "+$it" else it.toString() },
            subSelector = { r -> "Memasukkan ${r.goalsFor} • Kebobolan ${r.goalsAgainst}" }
        )

        val wins = buildCat(
            key = "team_wins",
            title = "Kemenangan Terbanyak",
            shortTitle = "Menang",
            unit = "M",
            sorted = rows.sortedWith(compareByDescending<StandingRow> { it.wins }.thenByDescending { it.points }),
            valueSelector = { it.wins },
            subSelector = { r ->
                val pct = if (r.played > 0) (r.wins * 100) / r.played else 0
                "Win rate $pct%"
            }
        )

        return listOf(attack, defense, gd, wins)
    }

    suspend fun fetchLeagueStats(leagueSlug: String): Result<LeagueStatsBundle> =
        withContext(Dispatchers.IO) {
            runCatching {
                val slug = if (leagueSlug == FootballEngine.ALL_LEAGUES_SLUG) "eng.1" else leagueSlug
                val table = FootballEngine.fetchLeagueStandingsTable(slug).getOrThrow()
                val teamCats = buildTeamCategoriesFromRows(table.rows)
                LeagueStatsBundle(
                    leagueSlug = slug,
                    playerCategories = emptyList(),
                    teamCategories = teamCats
                )
            }
        }
}
