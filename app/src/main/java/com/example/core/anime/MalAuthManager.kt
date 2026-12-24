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

object MalAuthManager {
    const val REDIRECT_SCHEME = "com.arc.app"
    const val REDIRECT_HOST = "mal-auth"
    const val REDIRECT_URI = "$REDIRECT_SCHEME://$REDIRECT_HOST"

    private const val AUTH_URL = "https://myanimelist.net/v1/oauth2/authorize"
    private const val TOKEN_URL = "https://myanimelist.net/v1/oauth2/token"
    private const val PLACEHOLDER_ID = "MY_MAL_CLIENT_ID"
    private const val PENDING_TTL_SECONDS = 600L
    private const val PKCE_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    private val secureRandom = SecureRandom()

    private val _authMessage = MutableStateFlow<String?>(null)
    val authMessage: StateFlow<String?> = _authMessage.asStateFlow()

    private val _isExchanging = MutableStateFlow(false)
    val isExchanging: StateFlow<Boolean> = _isExchanging.asStateFlow()

    private val _authCompletedTick = MutableStateFlow(0)
    val authCompletedTick: StateFlow<Int> = _authCompletedTick.asStateFlow()

    fun configuredClientId(): String? {
        val raw = BuildConfig.MAL_CLIENT_ID.trim()
        if (raw.isEmpty() || raw.equals(PLACEHOLDER_ID, ignoreCase = true)) return null
        return raw
    }

    fun isClientIdConfigured(): Boolean = configuredClientId() != null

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

    internal fun buildAuthorizeUrl(clientId: String, codeVerifier: String, state: String): String {
        fun enc(v: String) = URLEncoder.encode(v, StandardCharsets.UTF_8.name())
        // MyAnimeList OAuth2 requires code_challenge_method=plain
        return buildString {
            append(AUTH_URL)
            append("?response_type=code")
            append("&client_id=").append(enc(clientId))
            append("&code_challenge=").append(enc(codeVerifier))
            append("&code_challenge_method=plain")
            append("&state=").append(enc(state))
            append("&redirect_uri=").append(enc(REDIRECT_URI))
        }
    }

    suspend fun startLogin(context: Context, store: MalSessionStore): Result<Unit> {
        val clientId = configuredClientId()
            ?: return Result.failure(
                IllegalStateException(
                    "MAL_CLIENT_ID belum diatur di panel Secrets AI Studio."
                )
            )
        val verifier = generateCodeVerifier()
        val state = generateState()
        val nowSec = System.currentTimeMillis() / 1000L
        store.savePendingOAuth(state = state, codeVerifier = verifier, createdAtEpochSec = nowSec)

        val authUri = Uri.parse(buildAuthorizeUrl(clientId, verifier, state))
        val intent = Intent(Intent.ACTION_VIEW, authUri).apply {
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

        val clientId = configuredClientId()
            ?: run {
                val msg = "MAL_CLIENT_ID belum diatur di panel Secrets AI Studio."
                _authMessage.value = msg
                return Result.failure(IllegalStateException(msg))
            }

        _isExchanging.value = true
        return try {
            val tokenRes = exchangeToken(
                mapOf(
                    "client_id" to clientId,
                    "grant_type" to "authorization_code",
                    "code" to code,
                    "code_verifier" to pending.codeVerifier,
                    "redirect_uri" to REDIRECT_URI
                )
            )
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

        val clientId = configuredClientId() ?: return null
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
                        throw IllegalStateException(
                            parsedErr?.takeIf { it.isNotBlank() }
                                ?: "Server MyAnimeList menolak permintaan ($code)."
                        )
                    }
                    JSONObject(text)
                } finally {
                    conn.disconnect()
                }
            }
        }
}
