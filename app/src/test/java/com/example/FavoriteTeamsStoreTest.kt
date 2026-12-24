package com.example

import com.example.core.sports.FavoriteTeamsStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteTeamsStoreTest {

    @Test
    fun popularTeamsInitializeWithoutError() {
        assertTrue(FavoriteTeamsStore.POPULAR_TEAMS.isNotEmpty())
        assertTrue(FavoriteTeamsStore.POPULAR_TEAMS.all { it.key.isNotBlank() })
        assertEquals("manchestercity", FavoriteTeamsStore.normalizeKey("Man City"))
        assertEquals("parissaintgermain", FavoriteTeamsStore.normalizeKey("PSG"))
        assertEquals("arsenal", FavoriteTeamsStore.normalizeKey("Arsenal"))
        assertEquals("persibbandung", FavoriteTeamsStore.normalizeKey("Persib"))
        assertEquals("persijajakarta", FavoriteTeamsStore.normalizeKey("Persija"))
        assertTrue(FavoriteTeamsStore.POPULAR_TEAMS.any { it.leagueSlug == "idn.1" })
        assertTrue(com.example.core.sports.FootballEngine.LEAGUES.any { it.slug == "idn.1" })
        assertEquals(
            com.example.core.sports.FootballEngine.ALL_LEAGUES_SLUG,
            com.example.core.sports.FootballEngine.LEAGUES.first().slug
        )
        assertEquals(
            "uefa.champions",
            com.example.core.sports.FootballEngine.LEAGUES.first {
                it.slug != com.example.core.sports.FootballEngine.ALL_LEAGUES_SLUG
            }.slug
        )
        assertTrue(
            com.example.core.sports.FootballEngine.leagueRank("uefa.champions") <
                com.example.core.sports.FootballEngine.leagueRank("eng.1")
        )
        assertTrue(
            com.example.core.sports.FootballEngine.leagueRank("eng.1") <
                com.example.core.sports.FootballEngine.leagueRank("idn.1")
        )
    }
}
