package com.example.features.ibadah

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

enum class QuranReciter(
    val key: String,
    val displayName: String,
    val style: String,
    val everyAyahFolder: String,
    val quranFoundationPath: String? = null,
    val islamicNetworkEdition: String? = null
) {
    ALAFASY(
        key = "alafasy",
        displayName = "Mishary Rashid Alafasy",
        style = "Merdu & populer • 128 kbps",
        everyAyahFolder = "Alafasy_128kbps",
        quranFoundationPath = "Alafasy/mp3",
        islamicNetworkEdition = "128/ar.alafasy"
    ),
    SUDAIS(
        key = "sudais",
        displayName = "Abdurrahman As-Sudais",
        style = "Imam Masjidil Haram • 192 kbps",
        everyAyahFolder = "Abdurrahmaan_As-Sudais_192kbps",
        quranFoundationPath = "Sudais/mp3",
        islamicNetworkEdition = "192/ar.abdurrahmaansudais"
    ),
    SHURAIM(
        key = "shuraim",
        displayName = "Saud Ash-Shuraim",
        style = "Tegas & tartil • 128 kbps",
        everyAyahFolder = "Saood_ash-Shuraym_128kbps",
        quranFoundationPath = "Shuraym/mp3",
        islamicNetworkEdition = "64/ar.saoodshuraym"
    ),
    HUSARY(
        key = "husary",
        displayName = "Mahmoud Khalil Al-Husary",
        style = "Jelas untuk belajar tajwid • 128 kbps",
        everyAyahFolder = "Husary_128kbps",
        quranFoundationPath = null,
        islamicNetworkEdition = "128/ar.husary"
    ),
    GHAMDI(
        key = "ghamdi",
        displayName = "Saad Al-Ghamdi",
        style = "Tenang & hemat kuota • 40 kbps",
        everyAyahFolder = "Ghamadi_40kbps",
        quranFoundationPath = null,
        islamicNetworkEdition = null
    ),
    ABDUL_BASIT(
        key = "abdul_basit",
        displayName = "Abdul Basit (Murattal)",
        style = "Klasik & syahdu • 192 kbps",
        everyAyahFolder = "Abdul_Basit_Murattal_192kbps",
        quranFoundationPath = "AbdulBaset/Murattal/mp3",
        islamicNetworkEdition = "192/ar.abdulbasitmurattal"
    );

    fun ayahUrls(surahNumber: Int, ayahNumber: Int): List<String> {
        val code = String.format(Locale.US, "%03d%03d", surahNumber, ayahNumber)
        return buildList {
            add("https://everyayah.com/data/$everyAyahFolder/$code.mp3")
            add("https://www.everyayah.com/data/$everyAyahFolder/$code.mp3")
            quranFoundationPath?.let { path ->
                add("https://verses.quran.foundation/$path/$code.mp3")
            }
            islamicNetworkEdition?.let { edition ->
                val globalAyah = computeGlobalAyahNumber(surahNumber, ayahNumber)
                if (globalAyah > 0) {
                    add("https://cdn.islamic.network/quran/audio/$edition/$globalAyah.mp3")
                }
            }
        }
    }

    fun ayahUrl(surahNumber: Int, ayahNumber: Int): String =
        ayahUrls(surahNumber, ayahNumber).first()

    companion object {
        fun fromKey(key: String?): QuranReciter {
            return entries.firstOrNull { it.key == key } ?: ALAFASY
        }

        private fun computeGlobalAyahNumber(surahNumber: Int, ayahNumber: Int): Int {
            if (surahNumber !in 1..114 || ayahNumber <= 0) return -1
            var total = 0
            for (surah in QuranData.surahs) {
                if (surah.number < surahNumber) {
                    total += surah.ayahCount
                }
            }
            return total + ayahNumber
        }
    }
}

data class QuranPlaybackState(
    val isPlaying: Boolean = false,
    val isLoading: Boolean = false,
    val surahNumber: Int? = null,
    val ayahNumber: Int? = null,
    val totalAyat: Int = 0,
    val autoAdvance: Boolean = false,
    val reciterKey: String = QuranReciter.ALAFASY.key,
    val errorMessage: String? = null,
    val errorId: Long = 0L
)

object QuranAudioPlayer {
    private const val AUDIO_CACHE_DIR = "quran_audio"
    private const val MIN_MP3_BYTES = 1_024L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var mediaPlayer: MediaPlayer? = null
    private var fetchJob: Job? = null
    private var prefetchJob: Job? = null
    private var requestToken = 0
    private var audioManagerRef: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null

    private val _state = MutableStateFlow(QuranPlaybackState())
    val state: StateFlow<QuranPlaybackState> = _state.asStateFlow()

    private val legacyFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
            stop()
        }
    }

    private fun cacheFile(context: Context, reciter: QuranReciter, surahNumber: Int, ayahNumber: Int): File {
        val dir = File(File(context.applicationContext.filesDir, AUDIO_CACHE_DIR), reciter.key)
        if (!dir.exists()) dir.mkdirs()
        val code = String.format(Locale.US, "%03d%03d", surahNumber, ayahNumber)
        return File(dir, "$code.mp3")
    }

    private fun isValidMp3File(file: File): Boolean {
        if (!file.exists() || file.length() <= MIN_MP3_BYTES) return false
        return runCatching {
            FileInputStream(file).use { input ->
                val header = ByteArray(3)
                val read = input.read(header)
                if (read < 2) return@use false
                val b0 = header[0].toInt() and 0xFF
                val b1 = header[1].toInt() and 0xFF
                val b2 = if (read >= 3) header[2].toInt() and 0xFF else 0
                val hasId3 = b0 == 'I'.code && b1 == 'D'.code && b2 == '3'.code
                val hasFrameSync = b0 == 0xFF && (b1 and 0xE0) == 0xE0
                hasId3 || hasFrameSync
            }
        }.getOrDefault(false)
    }

    fun isAyahCached(context: Context, reciter: QuranReciter, surahNumber: Int, ayahNumber: Int): Boolean {
        return isValidMp3File(cacheFile(context, reciter, surahNumber, ayahNumber))
    }

    private fun requestAudioFocus(context: Context) {
        runCatching {
            val am = context.applicationContext.getSystemService(AudioManager::class.java) ?: return
            audioManagerRef = am
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val req = audioFocusRequest ?: AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    .setAcceptsDelayedFocusGain(false)
                    .setOnAudioFocusChangeListener(legacyFocusListener)
                    .build()
                    .also { audioFocusRequest = it }
                am.requestAudioFocus(req)
            } else {
                @Suppress("DEPRECATION")
                am.requestAudioFocus(legacyFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
            }
        }
    }

    private fun abandonAudioFocus() {
        runCatching {
            val am = audioManagerRef ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
            } else {
                @Suppress("DEPRECATION")
                am.abandonAudioFocus(legacyFocusListener)
            }
        }
    }

    private fun releaseCurrentPlayer() {
        val old = mediaPlayer
        mediaPlayer = null
        if (old != null) {
            runCatching { old.setOnPreparedListener(null) }
            runCatching { old.setOnCompletionListener(null) }
            runCatching { old.setOnErrorListener(null) }
            runCatching { if (old.isPlaying) old.stop() }
            runCatching { old.release() }
        }
    }

    fun stop() {
        requestToken++
        fetchJob?.cancel()
        fetchJob = null
        prefetchJob?.cancel()
        prefetchJob = null
        releaseCurrentPlayer()
        abandonAudioFocus()
        _state.value = QuranPlaybackState(reciterKey = _state.value.reciterKey)
    }

    fun toggleAyah(
        context: Context,
        surahNumber: Int,
        ayahNumber: Int,
        totalAyat: Int,
        reciter: QuranReciter,
        autoAdvance: Boolean
    ) {
        val cur = _state.value
        val sameAyah = cur.surahNumber == surahNumber && cur.ayahNumber == ayahNumber && cur.reciterKey == reciter.key
        if (sameAyah && (cur.isPlaying || cur.isLoading)) {
            stop()
            return
        }
        playAyah(context, surahNumber, ayahNumber, totalAyat, reciter, autoAdvance)
    }

    fun playPreview(context: Context, reciter: QuranReciter) {
        val cur = _state.value
        if (cur.reciterKey == reciter.key && cur.surahNumber == 1 && cur.ayahNumber == 1 && (cur.isPlaying || cur.isLoading)) {
            stop()
            return
        }
        playAyah(context, surahNumber = 1, ayahNumber = 1, totalAyat = 7, reciter = reciter, autoAdvance = false)
    }

    fun playAyah(
        context: Context,
        surahNumber: Int,
        ayahNumber: Int,
        totalAyat: Int,
        reciter: QuranReciter,
        autoAdvance: Boolean
    ) {
        val appCtx = context.applicationContext
        stop()
        val token = ++requestToken

        _state.value = QuranPlaybackState(
            isPlaying = false,
            isLoading = true,
            surahNumber = surahNumber,
            ayahNumber = ayahNumber,
            totalAyat = totalAyat,
            autoAdvance = autoAdvance,
            reciterKey = reciter.key,
            errorMessage = null
        )

        fetchJob = scope.launch {
            playAyahInternal(
                appCtx = appCtx,
                token = token,
                surahNumber = surahNumber,
                ayahNumber = ayahNumber,
                totalAyat = totalAyat,
                reciter = reciter,
                autoAdvance = autoAdvance,
                allowRetryFromNetwork = true
            )
        }
    }

    private suspend fun playAyahInternal(
        appCtx: Context,
        token: Int,
        surahNumber: Int,
        ayahNumber: Int,
        totalAyat: Int,
        reciter: QuranReciter,
        autoAdvance: Boolean,
        allowRetryFromNetwork: Boolean
    ) {
        val local = cacheFile(appCtx, reciter, surahNumber, ayahNumber)
        val hasValidCache = withContext(Dispatchers.IO) {
            if (isValidMp3File(local)) {
                true
            } else {
                if (local.exists()) runCatching { local.delete() }
                downloadAyahWithFallback(reciter, surahNumber, ayahNumber, local)
            }
        }

        if (token != requestToken) return

        if (!hasValidCache) {
            _state.value = _state.value.copy(
                isPlaying = false,
                isLoading = false,
                errorMessage = "Gagal memuat audio ayat. Periksa koneksi internet Anda.",
                errorId = System.currentTimeMillis()
            )
            return
        }

        startLocalMediaPlayer(
            appCtx = appCtx,
            localFile = local,
            token = token,
            surahNumber = surahNumber,
            ayahNumber = ayahNumber,
            totalAyat = totalAyat,
            reciter = reciter,
            autoAdvance = autoAdvance,
            allowRetryFromNetwork = allowRetryFromNetwork
        )
    }

    private fun downloadAyahWithFallback(
        reciter: QuranReciter,
        surahNumber: Int,
        ayahNumber: Int,
        target: File
    ): Boolean {
        val urls = reciter.ayahUrls(surahNumber, ayahNumber)
        for (urlStr in urls) {
            val temp = File(target.parentFile, "${target.name}.${System.nanoTime()}.tmp")
            val ok = runCatching {
                var conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 25_000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Arc/1.0")
                    setRequestProperty("Accept", "audio/mpeg,audio/*;q=0.9,*/*;q=0.5")
                }
                try {
                    var redirects = 0
                    while (conn.responseCode in listOf(301, 302, 303, 307, 308) && redirects < 4) {
                        val location = conn.getHeaderField("Location") ?: break
                        conn.disconnect()
                        conn = (URL(location).openConnection() as HttpURLConnection).apply {
                            instanceFollowRedirects = true
                            requestMethod = "GET"
                            connectTimeout = 10_000
                            readTimeout = 25_000
                            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) Arc/1.0")
                            setRequestProperty("Accept", "audio/mpeg,audio/*;q=0.9,*/*;q=0.5")
                        }
                        redirects++
                    }
                    if (conn.responseCode !in 200..299) {
                        return@runCatching false
                    }
                    conn.inputStream.use { input ->
                        temp.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (isValidMp3File(temp)) {
                        if (target.exists()) target.delete()
                        temp.renameTo(target)
                    } else {
                        false
                    }
                } finally {
                    conn.disconnect()
                }
            }.getOrDefault(false)

            if (ok && isValidMp3File(target)) {
                return true
            }
            if (temp.exists()) runCatching { temp.delete() }
        }
        return false
    }

    private fun prefetchNextAyah(
        appCtx: Context,
        reciter: QuranReciter,
        surahNumber: Int,
        nextAyah: Int,
        token: Int
    ) {
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            if (token != requestToken) return@launch
            val nextFile = cacheFile(appCtx, reciter, surahNumber, nextAyah)
            if (isValidMp3File(nextFile)) return@launch
            if (nextFile.exists()) runCatching { nextFile.delete() }
            downloadAyahWithFallback(reciter, surahNumber, nextAyah, nextFile)
        }
    }

    private fun startLocalMediaPlayer(
        appCtx: Context,
        localFile: File,
        token: Int,
        surahNumber: Int,
        ayahNumber: Int,
        totalAyat: Int,
        reciter: QuranReciter,
        autoAdvance: Boolean,
        allowRetryFromNetwork: Boolean
    ) {
        releaseCurrentPlayer()
        requestAudioFocus(appCtx)

        runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                // Always play via a local FileDescriptor so Android MediaPlayer never hits TLS/redirect/main-thread failures.
                FileInputStream(localFile).use { fis ->
                    setDataSource(fis.fd)
                }
                setOnPreparedListener { player ->
                    if (token != requestToken) {
                        runCatching { player.release() }
                        return@setOnPreparedListener
                    }
                    runCatching {
                        player.start()
                        _state.value = _state.value.copy(isPlaying = true, isLoading = false, errorMessage = null)
                        if (autoAdvance && ayahNumber < totalAyat) {
                            prefetchNextAyah(appCtx, reciter, surahNumber, ayahNumber + 1, token)
                        }
                    }.onFailure {
                        releaseCurrentPlayer()
                        abandonAudioFocus()
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            isLoading = false,
                            errorMessage = "Gagal memutar audio ayat.",
                            errorId = System.currentTimeMillis()
                        )
                    }
                }
                setOnCompletionListener {
                    if (token != requestToken) return@setOnCompletionListener
                    if (autoAdvance && ayahNumber < totalAyat) {
                        playAyah(appCtx, surahNumber, ayahNumber + 1, totalAyat, reciter, autoAdvance = true)
                    } else {
                        stop()
                    }
                }
                setOnErrorListener { failedMp, _, _ ->
                    if (token != requestToken) {
                        runCatching { failedMp.release() }
                        return@setOnErrorListener true
                    }
                    mediaPlayer = null
                    runCatching { failedMp.release() }
                    if (allowRetryFromNetwork) {
                        // Corrupt cached file — remove and fetch cleanly once from CDN fallback chain.
                        runCatching { if (localFile.exists()) localFile.delete() }
                        fetchJob = scope.launch {
                            playAyahInternal(
                                appCtx = appCtx,
                                token = token,
                                surahNumber = surahNumber,
                                ayahNumber = ayahNumber,
                                totalAyat = totalAyat,
                                reciter = reciter,
                                autoAdvance = autoAdvance,
                                allowRetryFromNetwork = false
                            )
                        }
                    } else {
                        abandonAudioFocus()
                        _state.value = _state.value.copy(
                            isPlaying = false,
                            isLoading = false,
                            errorMessage = "Gagal memutar audio qari. Coba pilih qari lain atau periksa koneksi.",
                            errorId = System.currentTimeMillis()
                        )
                    }
                    true
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }.onFailure {
            abandonAudioFocus()
            if (allowRetryFromNetwork) {
                runCatching { if (localFile.exists()) localFile.delete() }
                fetchJob = scope.launch {
                    playAyahInternal(
                        appCtx = appCtx,
                        token = token,
                        surahNumber = surahNumber,
                        ayahNumber = ayahNumber,
                        totalAyat = totalAyat,
                        reciter = reciter,
                        autoAdvance = autoAdvance,
                        allowRetryFromNetwork = false
                    )
                }
            } else {
                _state.value = _state.value.copy(
                    isPlaying = false,
                    isLoading = false,
                    errorMessage = "Gagal memulai pemutar audio Al-Qur'an.",
                    errorId = System.currentTimeMillis()
                )
            }
        }
    }
}
