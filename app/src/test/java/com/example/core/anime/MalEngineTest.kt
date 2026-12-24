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
    fun authorizeUrlCanOmitRedirectUri() {
        val url = MalAuthManager.buildAuthorizeUrl(
            clientId = "demo_client_123456",
            codeVerifier = "a".repeat(64),
            state = "state_xyz",
            includeRedirectUri = false
        )
        assertTrue(url.startsWith("https://myanimelist.net/v1/oauth2/authorize?"))
        assertFalse(url.contains("redirect_uri="))
    }

    @Test
    fun sanitizeAndValidateClientIdCatchesMalformedValues() {
        assertEquals("0123456789abcdef0123456789abcdef", MalAuthManager.sanitizeClientId("  \"0123456789abcdef0123456789abcdef\"  "))
        assertEquals("0123456789abcdef", MalAuthManager.sanitizeClientId("'0123456789abcdef'"))
        assertTrue(MalAuthManager.isValidClientIdFormat("0123456789abcdef0123456789abcdef"))
        assertFalse(MalAuthManager.isValidClientIdFormat("MY_MAL_CLIENT_ID"))
        assertFalse(MalAuthManager.isValidClientIdFormat("short"))
        assertFalse(MalAuthManager.isValidClientIdFormat("https://myanimelist.net/apiconfig"))
        assertFalse(MalAuthManager.isValidClientIdFormat("abc def 123456789012"))
    }

    @Test
    fun classifyAuthorizePreflightIdentifiesBasicAuthLoopCauses() {
        assertEquals(null, MalAuthManager.classifyAuthorizePreflight(302, null, "", null))
        assertEquals(null, MalAuthManager.classifyAuthorizePreflight(200, null, "", null))

        val invalidClientMsg = MalAuthManager.classifyAuthorizePreflight(
            statusCode = 401,
            wwwAuthHeader = "Basic realm=\"OAuth\"",
            responseBody = """{"error":"invalid_client","message":"Client authentication failed"}""",
            apiCheckPassed = false
        )
        assertTrue(invalidClientMsg!!.contains("401 invalid_client"))
        assertTrue(invalidClientMsg.contains("bukan Client Secret"))

        val oauthRejectedMsg = MalAuthManager.classifyAuthorizePreflight(
            statusCode = 401,
            wwwAuthHeader = "Basic realm=\"OAuth\"",
            responseBody = """{"error":"invalid_client"}""",
            apiCheckPassed = true
        )
        assertTrue(oauthRejectedMsg!!.contains("Other"))
        assertTrue(oauthRejectedMsg.contains("com.arc.app://mal-auth"))

        val redirectMismatchMsg = MalAuthManager.classifyAuthorizePreflight(
            statusCode = 400,
            wwwAuthHeader = null,
            responseBody = """{"error":"invalid_request","message":"Invalid redirect_uri"}""",
            apiCheckPassed = null
        )
        assertTrue(redirectMismatchMsg!!.contains("Redirect URI"))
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
                    "start_season": { "year": 2023, "season": "fall" },
                    "num_list_users": 1050000,
                    "num_scoring_users": 620000,
                    "rating": "pg_13",
                    "source": "manga",
                    "average_episode_duration": 1440,
                    "start_date": "2023-09-29",
                    "end_date": "2024-03-22",
                    "alternative_titles": { "en": "Frieren: Beyond Journey's End", "ja": "葬送のフリーレン" }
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
        assertEquals(1050000, item.members)
        assertEquals(620000, item.scoredBy)
        assertEquals("PG-13 (Remaja 13+)", item.displayRating)
        assertEquals("Manga", item.displaySource)
        assertEquals("24 mnt/ep", item.duration)
        assertEquals("2023-09-29 s/d 2024-03-22", item.airedString)
        assertEquals("Frieren: Beyond Journey's End", item.alternativeTitleEn)
        assertEquals("葬送のフリーレン", item.alternativeTitleJp)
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
                  "season": "spring",
                  "popularity": 3,
                  "members": 3400000,
                  "scored_by": 2100000,
                  "favorites": 230000,
                  "rating": "R - 17+ (violence & profanity)",
                  "source": "Manga",
                  "duration": "24 min per ep",
                  "aired": { "string": "Apr 5, 2009 to Jul 4, 2010" },
                  "title_english": "Fullmetal Alchemist: Brotherhood",
                  "title_japanese": "鋼の錬金術師 FULLMETAL ALCHEMIST",
                  "producers": [{ "name": "Aniplex" }],
                  "licensors": [{ "name": "Funimation" }]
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
        assertEquals(3, item.popularity)
        assertEquals(3400000, item.members)
        assertEquals(2100000, item.scoredBy)
        assertEquals(230000, item.favorites)
        assertEquals("R - 17+ (violence & profanity)", item.displayRating)
        assertEquals("Manga", item.displaySource)
        assertEquals("24 min per ep", item.duration)
        assertEquals("Apr 5, 2009 to Jul 4, 2010", item.airedString)
        assertEquals(listOf("Aniplex"), item.producers)
        assertEquals(listOf("Funimation"), item.licensors)
        assertEquals("鋼の錬金術師 FULLMETAL ALCHEMIST", item.alternativeTitleJp)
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

    @Test
    fun nextSeasonWrapsYearFromFallToWinter() {
        val cal = Calendar.getInstance()
        cal.set(2026, Calendar.JANUARY, 15)
        assertEquals(2026 to "spring", MalEngine.nextSeason(cal))

        cal.set(2026, Calendar.MAY, 10)
        assertEquals(2026 to "summer", MalEngine.nextSeason(cal))

        cal.set(2026, Calendar.AUGUST, 2)
        assertEquals(2026 to "fall", MalEngine.nextSeason(cal))

        cal.set(2026, Calendar.DECEMBER, 24)
        assertEquals(2027 to "winter", MalEngine.nextSeason(cal))
    }

    @Test
    fun formatJstToWibConvertsHoursAccurately() {
        assertEquals("21:00 WIB", MalEngine.formatJstToWib("23:00"))
        assertEquals("16:30 WIB", MalEngine.formatJstToWib("18:30"))
        assertEquals("22:30 WIB (H-1)", MalEngine.formatJstToWib("00:30"))
        assertEquals("23:15 WIB (H-1)", MalEngine.formatJstToWib("01:15"))
        assertEquals(null, MalEngine.formatJstToWib("Unknown"))
    }

    @Test
    fun scheduleDayParsesPluralAndCalendarDays() {
        assertEquals(MalScheduleDay.FRIDAY, MalScheduleDay.fromRawDay("Fridays"))
        assertEquals(MalScheduleDay.SUNDAY, MalScheduleDay.fromRawDay("sunday"))
        val cal = Calendar.getInstance()
        cal.set(2026, Calendar.DECEMBER, 24) // Thursday
        assertEquals(MalScheduleDay.THURSDAY, MalScheduleDay.today(cal))
    }

    @Test
    fun parseMalAndJikanMangaResponsesMapFieldsCorrectly() {
        val malRaw = """
            {
              "data": [
                {
                  "node": {
                    "id": 2,
                    "title": "Berserk",
                    "main_picture": { "large": "https://cdn.myanimelist.net/berserk.jpg" },
                    "mean": 9.47,
                    "rank": 1,
                    "num_chapters": 0,
                    "num_volumes": 42,
                    "media_type": "manga",
                    "status": "currently_publishing",
                    "genres": [{ "id": 1, "name": "Action" }],
                    "authors": [{ "node": { "first_name": "Kentarou", "last_name": "Miura" } }]
                  },
                  "list_status": {
                    "status": "reading",
                    "score": 10,
                    "num_chapters_read": 376,
                    "num_volumes_read": 41
                  }
                }
              ]
            }
        """.trimIndent()
        val malItems = MalEngine.parseMalMangaListResponse(JSONObject(malRaw))
        assertEquals(1, malItems.size)
        assertEquals("Berserk", malItems[0].title)
        assertEquals(42, malItems[0].numVolumes)
        assertEquals(listOf("Kentarou Miura"), malItems[0].authors)
        assertEquals(MalMangaReadStatus.READING, malItems[0].myListStatus?.status)
        assertEquals(376, malItems[0].myListStatus?.numChaptersRead)
        assertEquals("https://myanimelist.net/manga/2", malItems[0].malUrl)

        val jikanRaw = """
            {
              "data": [
                {
                  "mal_id": 13,
                  "title": "One Piece",
                  "images": { "jpg": { "large_image_url": "https://cdn.myanimelist.net/op.jpg" } },
                  "score": 9.22,
                  "rank": 3,
                  "chapters": null,
                  "volumes": null,
                  "type": "Manga",
                  "status": "Publishing",
                  "genres": [{ "name": "Adventure" }],
                  "authors": [{ "name": "Oda, Eiichiro" }]
                }
              ]
            }
        """.trimIndent()
        val jikanItems = MalEngine.parseJikanMangaListResponse(JSONObject(jikanRaw))
        assertEquals(1, jikanItems.size)
        assertEquals(13, jikanItems[0].id)
        assertEquals(0, jikanItems[0].numChapters)
        assertEquals(listOf("Oda, Eiichiro"), jikanItems[0].authors)
        assertEquals(MalDataSource.JIKAN, jikanItems[0].source)
    }

    @Test
    fun filterAndSortScheduleMatchesMalCalendarStrictlyAndSortsByTime() {
        val mondayLate = MalAnimeItem(
            id = 1, title = "Late", imageUrl = null,
            broadcastDay = "Mondays", broadcastTime = "23:30"
        )
        val mondayEarly = MalAnimeItem(
            id = 2, title = "Early", imageUrl = null,
            broadcastDay = "monday", broadcastTime = "09:00"
        )
        val mondayDuplicate = mondayEarly.copy(title = "Early Dup")
        val tuesdayShow = MalAnimeItem(
            id = 3, title = "Wrong Day", imageUrl = null,
            broadcastDay = "Tuesdays", broadcastTime = "18:00"
        )
        val missingDayShow = MalAnimeItem(
            id = 4, title = "No Day", imageUrl = null,
            broadcastDay = null, broadcastTime = "12:00"
        )

        val strict = MalEngine.filterAndSortScheduleForDay(
            items = listOf(mondayLate, tuesdayShow, mondayEarly, mondayDuplicate, missingDayShow),
            day = MalScheduleDay.MONDAY,
            allowMissingBroadcastDay = false
        )
        assertEquals(listOf(2, 1), strict.map { it.id })

        val lenient = MalEngine.filterAndSortScheduleForDay(
            items = listOf(mondayLate, tuesdayShow, missingDayShow),
            day = MalScheduleDay.MONDAY,
            allowMissingBroadcastDay = true
        )
        assertEquals(listOf(4, 1), lenient.map { it.id })
    }
}
