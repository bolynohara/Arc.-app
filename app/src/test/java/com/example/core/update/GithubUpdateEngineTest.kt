package com.example.core.update

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GithubUpdateEngineTest {

    @Test
    fun normalizeRepoSlugAcceptsSlugAndGithubUrls() {
        assertEquals("bolynohara/Arc.-app", GithubUpdateEngine.normalizeRepoSlug("bolynohara/Arc.-app"))
        assertEquals(
            "bolynohara/Arc.-app",
            GithubUpdateEngine.normalizeRepoSlug("https://github.com/bolynohara/Arc.-app.git")
        )
        assertEquals(
            "bolynohara/Arc.-app",
            GithubUpdateEngine.normalizeRepoSlug("https://github.com/bolynohara/Arc.-app/releases")
        )
        assertNull(GithubUpdateEngine.normalizeRepoSlug("https://evil.example.com/owner/repo"))
        assertNull(GithubUpdateEngine.normalizeRepoSlug("invalid"))
        assertNull(GithubUpdateEngine.normalizeRepoSlug(""))
    }

    @Test
    fun urlBuildersAndAllowlistWorkSecurely() {
        assertEquals("https://github.com/bolynohara/Arc.-app", GithubUpdateEngine.sourceUrl(GithubUpdateEngine.DEFAULT_REPO_SLUG))
        assertEquals("https://github.com/bolynohara/Arc.-app/releases", GithubUpdateEngine.releasesUrl(GithubUpdateEngine.DEFAULT_REPO_SLUG))
        assertEquals("https://github.com/bolynohara/Arc.-app/issues", GithubUpdateEngine.issuesUrl(GithubUpdateEngine.DEFAULT_REPO_SLUG))
        assertTrue(GithubUpdateEngine.isAllowedExternalUrl(GithubUpdateEngine.ISSUE_REPORT_URL))
        assertTrue(GithubUpdateEngine.isAllowedExternalUrl("https://github.com/bolynohara/Arc.-app/releases/download/v1.1/app.apk"))
        assertFalse(GithubUpdateEngine.isAllowedExternalUrl("http://github.com/bolynohara/Arc.-app"))
        assertFalse(GithubUpdateEngine.isAllowedExternalUrl("javascript:alert(1)"))
    }

    @Test
    fun compareVersionsHandlesNumericAndPrefixedTags() {
        assertTrue(GithubUpdateEngine.compareVersions("v1.0.10", "1.0.2") > 0)
        assertTrue(GithubUpdateEngine.compareVersions("v2.0", "1.9.9") > 0)
        assertEquals(0, GithubUpdateEngine.compareVersions("v1.2.0", "1.2"))
        assertTrue(GithubUpdateEngine.compareVersions("1.0.0", "1.1.0") < 0)
        assertEquals("1.2.3", GithubUpdateEngine.cleanVersionString("v1.2.3-beta+1"))
    }

    @Test
    fun parseReleaseJsonExtractsApkAssetAndMetadata() {
        val raw = """
            {
              "tag_name": "v1.2.0",
              "name": "Arc. v1.2.0",
              "body": "Menambahkan fitur jadwal mingguan dan manga.",
              "html_url": "https://github.com/bolynohara/arc/releases/tag/v1.2.0",
              "published_at": "2026-12-24T00:00:00Z",
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://github.com/bolynohara/arc/releases/download/v1.2.0/checksums.txt",
                  "size": 128
                },
                {
                  "name": "arc-v1.2.0-release.apk",
                  "browser_download_url": "https://github.com/bolynohara/arc/releases/download/v1.2.0/arc-v1.2.0-release.apk",
                  "size": 15728640
                }
              ]
            }
        """.trimIndent()

        val release = GithubUpdateEngine.parseReleaseJson(JSONObject(raw))
        assertEquals("v1.2.0", release.tagName)
        assertEquals("1.2.0", release.versionName)
        assertEquals("Arc. v1.2.0", release.title)
        assertEquals("arc-v1.2.0-release.apk", release.apkFileName)
        assertEquals(15728640L, release.apkSizeBytes)
        assertEquals("15.0 MB", GithubUpdateEngine.formatBytes(release.apkSizeBytes))
    }
}
