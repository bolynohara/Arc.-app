package com.example.core.anime

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

class MalAuthConfigException(message: String) : IllegalStateException(message)

object MalAuthManager {
    const val REDIRECT_SCHEME = "com.arc.app"
    const val REDIRECT_HOST = "mal-auth"
    const val REDIRECT_URI = "$REDIRECT_SCHEME://$REDIRECT_HOST"

    const val API_CONFIG_URL = "https://myanimelist.net/apiconfig"
    const val WEB_LOGIN_URL = "https://myanimelist.net/login.php"
    const val DIALOG_AUTH_URL = "https://myanimelist.net/dialog/authorization"
    private const val AUTH_URL = "https://myanimelist.net/v1/oauth2/authorize"
    private const val TOKEN_URL = "https://myanimelist.net/v1/oauth2/token"
    private const val API_CHECK_URL = "https://api.myanimelist.net/v2/anime/1?fields=id"
    private const val PLACEHOLDER_ID = "MY_MAL_CLIENT_ID"
    private const val PENDING_TTL_SECONDS = 600L
    private const val PREFLIGHT_TIMEOUT_MS = 10_000
    private val CLIENT_ID_REGEX = Regex("^[A-Za-z0-9_-]{16,128}$")
    private const val PKCE_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    private val secureRandom = SecureRandom()

    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage.asStateFlow()

    private val _isExchanging = MutableStateFlow(false)
    val isExchanging: StateFlow<Boolean> = _isExchanging.asStateFlow()

    private val _authCompletedTick = MutableStateFlow(0)
    val authCompletedTick: StateFlow<Int> = _authCompletedTick.asStateFlow()

    internal fun sanitizeClientId(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.length >= 2 &&
            ((trimmed.startsWith('"') && trimmed.endsWith('"')) ||
                (trimmed.startsWith('\'') && trimmed.endsWith('\'')))
        ) {
            trimmed.substring(1, trimmed.length - 1).trim()
        } else {
            trimmed
        }
    }

    internal fun isValidClientIdFormat(clientId: String): Boolean {
        if (clientId.isEmpty() || clientId.equals(PLACEHOLDER_ID, ignoreCase = true)) return false
        return CLIENT_ID_REGEX.matches(clientId)
    }

    fun configuredClientId(): String? {
        val cleaned = sanitizeClientId(BuildConfig.MAL_CLIENT_ID)
        if (cleaned.isEmpty() || cleaned.equals(PLACEHOLDER_ID, ignoreCase = true)) return null
        return cleaned
    }

    /**
     * User-saved custom Client ID takes precedence over BuildConfig so users can recover
     * if a build-time Client ID is invalid or misconfigured.
     */
    suspend fun resolveClientId(store: MalSessionStore): String? {
        val custom = sanitizeClientId(store.getCustomClientId())
        if (custom.isNotEmpty() && !custom.equals(PLACEHOLDER_ID, ignoreCase = true)) {
            return custom
        }
        return configuredClientId()
    }

    fun isClientIdConfigured(): Boolean = configuredClientId() != null

    fun openApiConfig(context: Context): Result<Unit> = openExternalMalUrl(context, API_CONFIG_URL)

    fun openWebLogin(context: Context): Result<Unit> = openExternalMalUrl(context, WEB_LOGIN_URL)

    fun openAuthorizationDialog(context: Context): Result<Unit> = openApiConfig(context)

    private fun openExternalMalUrl(context: Context, url: String): Result<Unit> {
        if (!isAllowedExternalUrl(url)) {
            return Result.failure(IllegalArgumentException("URL MyAnimeList tidak valid."))
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }
    }

    fun clearAuthMessage() {
        _authMessage.value = null
    }

    fun isMalRedirectUri(uri: Uri?): Boolean {
        if (uri == null) return false
        return uri.scheme.equals(REDIRECT_SCHEME, ignoreCase = true) &&
            uri.host.equals(REDIRECT_HOST, ignoreCase = true)
    }

    private fun randomUnreservedString(length: Int): String {
        val chars = CharArray(length)
        val alphaLen = PKCE_ALPHABET.length
        for (i in 0 until length) {
            chars[i] = PKCE_ALPHABET[secureRandom.nextInt(alphaLen)]
        }
        return String(chars)
    }

    /** Generates a RFC 7636 / MAL-compliant URL-safe code verifier (43–128 chars). */
    internal fun generateCodeVerifier(length: Int = 128): String =
        randomUnreservedString(length.coerceIn(43, 128))

    internal fun generateState(length: Int = 43): String =
        randomUnreservedString(length.coerceAtLeast(32))

    internal fun constantTimeEquals(a: String, b: String): Boolean {
        val aBytes = a.toByteArray(StandardCharsets.UTF_8)
        val bBytes = b.toByteArray(StandardCharsets.UTF_8)
        return aBytes.isNotEmpty() && MessageDigest.isEqual(aBytes, bBytes)
    }

    internal fun buildAuthorizeUrl(
        clientId: String,
        codeVerifier: String,
        state: String,
        includeRedirectUri: Boolean = true
    ): String {
        fun enc(v: String) = URLEncoder.encode(v, StandardCharsets.UTF_8.name())
        // MyAnimeList OAuth2 requires code_challenge_method=plain
        return buildString {
            append(AUTH_URL)
            append("?response_type=code")
            append("&client_id=").append(enc(clientId))
            append("&code_challenge=").append(enc(codeVerifier))
            append("&code_challenge_method=plain")
            append("&state=").append(enc(state))
            if (includeRedirectUri) {
                append("&redirect_uri=").append(enc(REDIRECT_URI))
            }
        }
    }

    internal fun classifyAuthorizePreflight(
        statusCode: Int,
        wwwAuthHeader: String?,
        responseBody: String,
        apiCheckPassed: Boolean?
    ): String? {
        if (statusCode in 200..399) return null
        val isBasicChallenge = statusCode == 401 ||
            wwwAuthHeader.orEmpty().contains("basic", ignoreCase = true)
        val bodyLower = responseBody.lowercase()
        return when {
            isBasicChallenge && apiCheckPassed == true ->
                "Client ID valid untuk API publik, tetapi ditolak OAuth (401) yang memicu popup login berulang di Chrome. Pastikan App Type di myanimelist.net/apiconfig adalah 'Other' dan App Redirect URL persis $REDIRECT_URI."
            isBasicChallenge ->
                "Client ID ditolak MyAnimeList (401 invalid_client) sehingga memicu popup username/sandi berulang di Chrome. Pastikan Anda memasukkan Client ID (bukan Client Secret) dari myanimelist.net/apiconfig."
            statusCode == 400 && bodyLower.contains("redirect") ->
                "Redirect URI tidak cocok. Pastikan App Redirect URL di myanimelist.net/apiconfig diisi persis: $REDIRECT_URI."
            else ->
                "Server OAuth MyAnimeList menolak permintaan ($statusCode). Periksa Client ID, App Type 'Other', dan Redirect URL $REDIRECT_URI."
        }
    }

    private data class PreflightResponse(
        val code: Int,
        val wwwAuthHeader: String?,
        val body: String
    )

    private suspend fun probeAuthorizeUrl(url: String): Result<PreflightResponse> =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = PREFLIGHT_TIMEOUT_MS
                    readTimeout = PREFLIGHT_TIMEOUT_MS
                    setRequestProperty("Accept", "text/html,application/json")
                }
                try {
                    val code = conn.responseCode
                    val wwwAuth = conn.getHeaderField("WWW-Authenticate")
                    val body = if (code >= 400) {
                        conn.errorStream?.let {
                            BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).use { r ->
                                r.readText().take(512)
                            }
                        }.orEmpty()
                    } else {
                        ""
                    }
                    PreflightResponse(code = code, wwwAuthHeader = wwwAuth, body = body)
                } finally {
                    conn.disconnect()
                }
            }
        }

    private suspend fun probeApiClientId(clientId: String): Boolean =
        withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(API_CHECK_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    instanceFollowRedirects = false
                    connectTimeout = PREFLIGHT_TIMEOUT_MS
                    readTimeout = PREFLIGHT_TIMEOUT_MS
                    setRequestProperty("X-MAL-CLIENT-ID", clientId)
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    conn.responseCode in 200..299
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(false)
        }

    suspend fun startLogin(context: Context, store: MalSessionStore): Result<Unit> {
        val rawClientId = resolveClientId(store)
            ?: return Result.failure(
                MalAuthConfigException(
                    "MAL Client ID belum diatur. Buka myanimelist.net/apiconfig, buat app bertipe 'Other' dengan Redirect URL $REDIRECT_URI."
                )
            )
        val clientId = sanitizeClientId(rawClientId)
        if (!isValidClientIdFormat(clientId)) {
            return Result.failure(
                MalAuthConfigException(
                    "Format MAL Client ID tidak valid. Masukkan hanya Client ID (huruf/angka, tanpa spasi atau URL) dari myanimelist.net/apiconfig."
                )
            )
        }

        val verifier = generateCodeVerifier()
        val state = generateState()
        val urlWithRedirect = buildAuthorizeUrl(clientId, verifier, state, includeRedirectUri = true)

        // Pre-flight check prevents Chrome from getting stuck in an HTTP 401 Basic Auth popup loop
        val primaryProbe = probeAuthorizeUrl(urlWithRedirect).getOrElse {
            return Result.failure(
                IllegalStateException("Tidak dapat terhubung ke MyAnimeList. Periksa koneksi internet Anda lalu coba lagi.")
            )
        }

        var chosenUrl = urlWithRedirect
        var useRedirectUri = true
        if (primaryProbe.code !in 200..399) {
            val urlWithoutRedirect = buildAuthorizeUrl(clientId, verifier, state, includeRedirectUri = false)
            val fallbackProbe = probeAuthorizeUrl(urlWithoutRedirect).getOrNull()
            if (fallbackProbe != null && fallbackProbe.code in 200..399) {
                chosenUrl = urlWithoutRedirect
                useRedirectUri = false
            } else {
                val apiOk = if (primaryProbe.code == 401 ||
                    primaryProbe.wwwAuthHeader.orEmpty().contains("basic", ignoreCase = true)
                ) {
                    probeApiClientId(clientId)
                } else {
                    null
                }
                val reason = classifyAuthorizePreflight(
                    statusCode = primaryProbe.code,
                    wwwAuthHeader = primaryProbe.wwwAuthHeader,
                    responseBody = primaryProbe.body,
                    apiCheckPassed = apiOk
                ) ?: "Gagal memvalidasi otorisasi MyAnimeList."
                return Result.failure(MalAuthConfigException(reason))
            }
        }

        val nowSec = System.currentTimeMillis() / 1000L
        store.savePendingOAuth(
            state = state,
            codeVerifier = verifier,
            createdAtEpochSec = nowSec,
            useRedirectUri = useRedirectUri
        )

        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(chosenUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
        }.onFailure {
            store.consumePendingOAuth()
        }
    }

    suspend fun handleRedirectUri(context: Context, uri: Uri): Result<MalSession> {
        if (!isMalRedirectUri(uri)) {
            return Result.failure(IllegalArgumentException("URI redirect tidak valid"))
        }
        val store = MalSessionStore(context.applicationContext)
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) {
            store.consumePendingOAuth()
            val message = when (error) {
                "access_denied" -> "Login MyAnimeList dibatalkan oleh pengguna."
                else -> "Otorisasi MyAnimeList gagal: $error"
            }
            _authMessage.value = message
            return Result.failure(IllegalStateException(message))
        }

        val code = uri.getQueryParameter("code").orEmpty().trim()
        val returnedState = uri.getQueryParameter("state").orEmpty().trim()
        val pending = store.consumePendingOAuth()
        val nowSec = System.currentTimeMillis() / 1000L

        if (code.isEmpty() || returnedState.isEmpty() || pending.codeVerifier.isEmpty()) {
            val msg = "Sesi login MyAnimeList tidak lengkap. Silakan ulangi login."
            _authMessage.value = msg
            return Result.failure(IllegalStateException(msg))
        }
        if (nowSec - pending.createdAtEpochSec > PENDING_TTL_SECONDS) {
            val msg = "Sesi login MyAnimeList sudah kedaluwarsa. Silakan ulangi."
            _authMessage.value = msg
            return Result.failure(IllegalStateException(msg))
        }
        if (!constantTimeEquals(pending.state, returnedState)) {
            val msg = "Validasi keamanan login tidak cocok. Silakan ulangi login."
            _authMessage.value = msg
            return Result.failure(SecurityException(msg))
        }

        val clientId = resolveClientId(store)
            ?: run {
                val msg = "MAL Client ID belum diatur. Masukkan Client ID dari myanimelist.net/apiconfig."
                _authMessage.value = msg
                return Result.failure(IllegalStateException(msg))
            }

        _isExchanging.value = true
        return try {
            val tokenParams = buildMap {
                put("client_id", clientId)
                put("grant_type", "authorization_code")
                put("code", code)
                put("code_verifier", pending.codeVerifier)
                if (pending.useRedirectUri) {
                    put("redirect_uri", REDIRECT_URI)
                }
            }
            val tokenRes = exchangeToken(tokenParams)
            tokenRes.fold(
                onSuccess = { json ->
                    val access = json.getString("access_token")
                    val refresh = json.getString("refresh_token")
                    val expiresIn = json.optLong("expires_in", 3600L)
                    val expiresAt = (System.currentTimeMillis() / 1000L) + expiresIn
                    store.saveTokens(access, refresh, expiresAt)

                    // Fetch profile & stats right away
                    MalEngine.fetchMyProfile(access).onSuccess { profile ->
                        store.saveProfile(
                            userId = profile.userId,
                            username = profile.username,
                            avatarUrl = profile.avatarUrl,
                            stats = profile.stats
                        )
                    }
                    val session = store.currentSession()
                    _authMessage.value = if (session.username.isNotBlank()) {
                        "Berhasil login sebagai ${session.username}"
                    } else {
                        "Berhasil terhubung ke MyAnimeList!"
                    }
                    _authCompletedTick.value++
                    Result.success(session)
                },
                onFailure = { err ->
                    val msg = err.message ?: "Gagal menukar kode login MyAnimeList."
                    _authMessage.value = msg
                    Result.failure(err)
                }
            )
        } finally {
            _isExchanging.value = false
        }
    }

    suspend fun getValidAccessToken(store: MalSessionStore): String? {
        val session = store.currentSession()
        if (!session.isLoggedIn) return null
        if (!session.isExpired()) return session.accessToken

        val clientId = resolveClientId(store) ?: return null
        val refreshRes = exchangeToken(
            mapOf(
                "client_id" to clientId,
                "grant_type" to "refresh_token",
                "refresh_token" to session.refreshToken
            )
        )
        return refreshRes.fold(
            onSuccess = { json ->
                val access = json.optString("access_token")
                val refresh = json.optString("refresh_token").ifBlank { session.refreshToken }
                val expiresIn = json.optLong("expires_in", 3600L)
                if (access.isBlank()) {
                    null
                } else {
                    store.saveTokens(
                        accessToken = access,
                        refreshToken = refresh,
                        expiresAtEpochSec = (System.currentTimeMillis() / 1000L) + expiresIn
                    )
                    access
                }
            },
            onFailure = { null }
        )
    }

    suspend fun logout(store: MalSessionStore) {
        store.clearSession()
        _authMessage.value = "Berhasil keluar dari akun MyAnimeList."
    }

    internal fun isAllowedExternalUrl(rawUrl: String): Boolean {
        val parsed = runCatching { URL(rawUrl) }.getOrNull() ?: return false
        if (!parsed.protocol.equals("https", ignoreCase = true)) return false
        val host = parsed.host.lowercase()
        return host == "myanimelist.net" || host == "www.myanimelist.net"
    }

    private suspend fun exchangeToken(params: Map<String, String>): Result<JSONObject> =
        withContext(Dispatchers.IO) {
            runCatching {
                val body = params.entries.joinToString("&") { (k, v) ->
                    "${URLEncoder.encode(k, StandardCharsets.UTF_8.name())}=" +
                        URLEncoder.encode(v, StandardCharsets.UTF_8.name())
                }
                val conn = (URL(TOKEN_URL).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 15_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    setRequestProperty("Accept", "application/json")
                }
                try {
                    OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { it.write(body) }
                    val code = conn.responseCode
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    val text = stream?.let {
                        BufferedReader(InputStreamReader(it, StandardCharsets.UTF_8)).use { r -> r.readText() }
                    }.orEmpty()
                    if (code !in 200..299) {
                        val parsedErr = runCatching { JSONObject(text).optString("message") }.getOrNull()
                        val msg = if (code == 401) {
                            "Client ID ditolak MyAnimeList (401). Pastikan App Type di myanimelist.net/apiconfig adalah 'Other'."
                        } else {
                            parsedErr?.takeIf { it.isNotBlank() }
                                ?: "Server MyAnimeList menolak permintaan ($code)."
                        }
                        throw IllegalStateException(msg)
                    }
                    JSONObject(text)
                } finally {
                    conn.disconnect()
                }
            }
        }
}
