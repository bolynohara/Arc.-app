package com.example.core.anime

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
class MalEngineTest {

    @Test
    fun pkceAndStateGenerationAreValidAndUnique() {
        val v1 = MalAuthManager.generateCodeVerifier()
        val v2 = MalAuthManager.generateCodeVerifier()
        assertEquals(128, v1.length)
        assertNotEquals(v1, v2)
        assertTrue(v1.all { it.isLetterOrDigit() || it in "-._~" })

        val s1 = MalAuthManager.generateState()
        val s2 = MalAuthManager.generateState()
        assertTrue(s1.length >= 32)
        assertNotEquals(s1, s2)
    }

    @Test
    fun constantTimeEqualsValidatesExactMatch() {
        assertTrue(MalAuthManager.constantTimeEquals("abc123", "abc123"))
        assertFalse(MalAuthManager.constantTimeEquals("abc123", "abc124"))
        assertFalse(MalAuthManager.constantTimeEquals("", ""))
    }

    @Test
    fun allowedExternalUrlRestrictsToHttpsMal() {
        assertTrue(MalAuthManager.isAllowedExternalUrl("https://myanimelist.net/anime/5114"))
        assertTrue(MalAuthManager.isAllowedExternalUrl("https://www.myanimelist.net/anime/1"))
        assertFalse(MalAuthManager.isAllowedExternalUrl("http://myanimelist.net/anime/5114"))
        assertFalse(MalAuthManager.isAllowedExternalUrl("javascript:alert(1)"))
        assertFalse(MalAuthManager.isAllowedExternalUrl("https://evil.example.com/anime/1"))
    }

    @Test
    fun authorizeUrlContainsPkcePlainAndRedirect() {
        val url = MalAuthManager.buildAuthorizeUrl(
            clientId = "demo_client_123",
            codeVerifier = "a".repeat(64),
            state = "state_xyz"
        )
        assertTrue(url.startsWith("https://myanimelist.net/v1/oauth2/authorize?"))
        assertTrue(url.contains("client_id=demo_client_123"))
        assertTrue(url.contains("code_challenge_method=plain"))
        assertTrue(url.contains("state=state_xyz"))
        assertTrue(url.contains("redirect_uri=com.arc.app%3A%2F%2Fmal-auth"))
    }

    @Test
    fun parseMalListResponseMapsFieldsAndListStatus() {
        val raw = """
            {
              "data": [
                {
                  "node": {
                    "id": 52991,
                    "title": "Sousou no Frieren",
                    "main_picture": { "large": "https://cdn.myanimelist.net/frieren.jpg" },
                    "mean": 9.31,
                    "rank": 1,
                    "num_episodes": 28,
                    "media_type": "tv",
                    "status": "finished_airing",
                    "genres": [{ "id": 2, "name": "Adventure" }, { "id": 10, "name": "Fantasy" }],
                    "studios": [{ "id": 11, "name": "Madhouse" }],
                    "start_season": { "year": 2023, "season": "fall" }
                  },
                  "list_status": {
                    "status": "completed",
                    "score": 10,
                    "num_episodes_watched": 28
                  }
                }
              ]
            }
        """.trimIndent()

        val items = MalEngine.parseMalListResponse(JSONObject(raw))
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals(52991, item.id)
        assertEquals("Sousou no Frieren", item.title)
        assertEquals(1, item.rank)
        assertEquals(28, item.numEpisodes)
        assertEquals(MalWatchStatus.COMPLETED, item.myListStatus?.status)
        assertEquals(10, item.myListStatus?.score)
        assertEquals(28, item.myListStatus?.numEpisodesWatched)
        assertEquals(MalDataSource.MAL_API, item.source)
        assertEquals(listOf("Adventure", "Fantasy"), item.genres)
        assertEquals(listOf("Madhouse"), item.studios)
    }

    @Test
    fun parseJikanListResponseMapsFields() {
        val raw = """
            {
              "data": [
                {
                  "mal_id": 5114,
                  "title": "Fullmetal Alchemist: Brotherhood",
                  "images": { "jpg": { "large_image_url": "https://cdn.myanimelist.net/fmab.jpg" } },
                  "score": 9.09,
                  "rank": 2,
                  "episodes": 64,
                  "type": "TV",
                  "status": "Finished Airing",
                  "genres": [{ "name": "Action" }],
                  "studios": [{ "name": "Bones" }],
                  "year": 2009,
                  "season": "spring"
                }
              ]
            }
        """.trimIndent()

        val items = MalEngine.parseJikanListResponse(JSONObject(raw))
        assertEquals(1, items.size)
        val item = items.first()
        assertEquals(5114, item.id)
        assertEquals(64, item.numEpisodes)
        assertEquals(MalDataSource.JIKAN, item.source)
        assertEquals("https://myanimelist.net/anime/5114", item.malUrl)
    }

    @Test
    fun currentSeasonMapsCalendarMonthsAccurately() {
        val cal = Calendar.getInstance()
        cal.set(2026, Calendar.JANUARY, 15)
        assertEquals(2026 to "winter", MalEngine.currentSeason(cal))

        cal.set(2026, Calendar.MAY, 10)
        assertEquals(2026 to "spring", MalEngine.currentSeason(cal))

        cal.set(2026, Calendar.AUGUST, 2)
        assertEquals(2026 to "summer", MalEngine.currentSeason(cal))

        cal.set(2026, Calendar.NOVEMBER, 20)
        assertEquals(2026 to "fall", MalEngine.currentSeason(cal))
    }
}
