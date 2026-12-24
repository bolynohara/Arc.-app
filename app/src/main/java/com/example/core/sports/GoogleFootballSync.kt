package com.example.core.sports

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URLEncoder

/**
 * Helper to build external Google Search URLs for matches, leagues, and teams.
 * All in-app football data comes strictly from FootballData.io and API-Ninjas.
 */
object GoogleFootballSync {

    fun buildGoogleLeagueQuery(leagueSlug: String, mode: String = "skor"): String {
        val leagueName = when (leagueSlug) {
            FootballEngine.ALL_LEAGUES_SLUG -> "sepak bola liga eropa"
            "idn.1" -> "BRI Liga 1 Indonesia"
            "eng.1" -> "Premier League"
            "esp.1" -> "LaLiga"
            "ita.1" -> "Serie A"
            "ger.1" -> "Bundesliga"
            "fra.1" -> "Ligue 1"
            "uefa.champions" -> "UEFA Champions League"
            "uefa.europa" -> "UEFA Europa League"
            "uefa.europa.conf" -> "UEFA Conference League"
            "ned.1" -> "Eredivisie"
            "por.1" -> "Primeira Liga"
            "usa.1" -> "MLS"
            else -> FootballEngine.LEAGUES.firstOrNull { it.slug == leagueSlug }?.name ?: "sepak bola"
        }
        return when (mode) {
            "klasemen" -> "klasemen $leagueName terbaru"
            "jadwal" -> "jadwal hasil skor $leagueName terbaru"
            else -> "hasil skor live jadwal $leagueName"
        }
    }

    fun buildGoogleSearchUrl(query: String): String {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return "https://www.google.com/search?q=$encoded&hl=id"
    }

    fun buildMatchGoogleUrl(match: FootballMatch): String {
        val q = "${match.home.name} vs ${match.away.name} ${match.leagueName} skor"
        return buildGoogleSearchUrl(q)
    }

    fun buildTeamGoogleUrl(teamName: String, leagueName: String): String {
        val q = "$teamName $leagueName klasemen jadwal hasil"
        return buildGoogleSearchUrl(q)
    }

    fun openInBrowser(context: Context, url: String) {
        if (url.isBlank()) return
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
