package com.example.core.market

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class MarketCategory(val label: String) {
    FAVORITE("Favorit"),
    IDX("IDX"),
    GLOBAL("Global"),
    FOREX("Valas"),
    CRYPTO("Crypto")
}

enum class MarketTimeframe(
    val label: String,
    val yahooRange: String,
    val yahooInterval: String,
    val cgDays: String
) {
    D1("1H", "1d", "5m", "1"),
    D7("1M", "5d", "30m", "7"),
    M1("1B", "1mo", "1d", "30"),
    M3("3B", "3mo", "1d", "90"),
    Y1("1T", "1y", "1wk", "365")
}

data class MarketQuote(
    val id: String,
    val symbol: String,
    val displayCode: String,
    val name: String,
    val subtitle: String,
    val category: MarketCategory,
    val price: Double,
    val previousClose: Double,
    val changeValue: Double,
    val changePercent: Double,
    val currency: String,
    val dayHigh: Double = 0.0,
    val dayLow: Double = 0.0,
    val volume: Double = 0.0,
    val marketCap: Double = 0.0,
    val week52High: Double = 0.0,
    val week52Low: Double = 0.0,
    val sparkline: List<Float> = emptyList(),
    val logoUrl: String = "",
    val usdToIdrRate: Double = 0.0,
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val provider: String = ""
)

data class MarketChartPoint(
    val timestampMillis: Long,
    val price: Double
)

data class MarketBatchResult(
    val quotes: List<MarketQuote>,
    val usdToIdr: Double,
    val syncedAtMillis: Long
)

private data class SeedAsset(
    val symbol: String,
    val displayCode: String,
    val name: String,
    val subtitle: String,
    val category: MarketCategory,
    val binanceSymbol: String = ""
)

object MarketEngine {

    private val idLocale = Locale.forLanguageTag("id-ID")
    private val logoCache = object : LruCache<String, ImageBitmap>(64) {}

    private val IDX_ASSETS = listOf(
        SeedAsset("^JKSE", "IHSG", "Indeks Harga Saham Gabungan", "Indeks BEI", MarketCategory.IDX),
        SeedAsset("BBCA.JK", "BBCA", "Bank Central Asia Tbk", "Perbankan", MarketCategory.IDX),
        SeedAsset("BBRI.JK", "BBRI", "Bank Rakyat Indonesia Tbk", "Perbankan", MarketCategory.IDX),
        SeedAsset("BMRI.JK", "BMRI", "Bank Mandiri Tbk", "Perbankan", MarketCategory.IDX),
        SeedAsset("BBNI.JK", "BBNI", "Bank Negara Indonesia Tbk", "Perbankan", MarketCategory.IDX),
        SeedAsset("TLKM.JK", "TLKM", "Telkom Indonesia Tbk", "Telekomunikasi", MarketCategory.IDX),
        SeedAsset("ASII.JK", "ASII", "Astra International Tbk", "Konglomerasi", MarketCategory.IDX),
        SeedAsset("GOTO.JK", "GOTO", "GoTo Gojek Tokopedia Tbk", "Teknologi", MarketCategory.IDX),
        SeedAsset("ICBP.JK", "ICBP", "Indofood CBP Sukses Makmur", "Konsumer", MarketCategory.IDX),
        SeedAsset("UNVR.JK", "UNVR", "Unilever Indonesia Tbk", "Konsumer", MarketCategory.IDX),
        SeedAsset("ANTM.JK", "ANTM", "Aneka Tambang Tbk", "Pertambangan", MarketCategory.IDX),
        SeedAsset("ADRO.JK", "ADRO", "Alamtri Resources Indonesia", "Energi", MarketCategory.IDX)
    )

    private val GLOBAL_ASSETS = listOf(
        SeedAsset("^GSPC", "SPX", "S&P 500", "Indeks AS", MarketCategory.GLOBAL),
        SeedAsset("^IXIC", "IXIC", "Nasdaq Composite", "Indeks Teknologi AS", MarketCategory.GLOBAL),
        SeedAsset("GC=F", "GOLD", "Emas Berjangka (XAU)", "Komoditas", MarketCategory.GLOBAL),
        SeedAsset("AAPL", "AAPL", "Apple Inc.", "NASDAQ", MarketCategory.GLOBAL),
        SeedAsset("NVDA", "NVDA", "NVIDIA Corp.", "NASDAQ", MarketCategory.GLOBAL),
        SeedAsset("MSFT", "MSFT", "Microsoft Corp.", "NASDAQ", MarketCategory.GLOBAL),
        SeedAsset("GOOGL", "GOOGL", "Alphabet Inc.", "NASDAQ", MarketCategory.GLOBAL),
        SeedAsset("AMZN", "AMZN", "Amazon.com Inc.", "NASDAQ", MarketCategory.GLOBAL),
        SeedAsset("TSLA", "TSLA", "Tesla Inc.", "NASDAQ", MarketCategory.GLOBAL),
        SeedAsset("META", "META", "Meta Platforms Inc.", "NASDAQ", MarketCategory.GLOBAL)
    )

    private val FOREX_ASSETS = listOf(
        SeedAsset("USDIDR=X", "USD/IDR", "Dolar AS ke Rupiah", "Kurs Utama", MarketCategory.FOREX),
        SeedAsset("EURIDR=X", "EUR/IDR", "Euro ke Rupiah", "Eropa", MarketCategory.FOREX),
        SeedAsset("GBPIDR=X", "GBP/IDR", "Pound Sterling ke Rupiah", "Inggris", MarketCategory.FOREX),
        SeedAsset("SGDIDR=X", "SGD/IDR", "Dolar Singapura ke Rupiah", "ASEAN", MarketCategory.FOREX),
        SeedAsset("MYRIDR=X", "MYR/IDR", "Ringgit Malaysia ke Rupiah", "ASEAN", MarketCategory.FOREX),
        SeedAsset("JPYIDR=X", "JPY/IDR", "Yen Jepang ke Rupiah", "Asia", MarketCategory.FOREX),
        SeedAsset("AUDIDR=X", "AUD/IDR", "Dolar Australia ke Rupiah", "Oseania", MarketCategory.FOREX),
        SeedAsset("CNYIDR=X", "CNY/IDR", "Yuan Tiongkok ke Rupiah", "Asia", MarketCategory.FOREX),
        SeedAsset("SARIDR=X", "SAR/IDR", "Riyal Saudi ke Rupiah", "Timur Tengah", MarketCategory.FOREX),
        SeedAsset("KRWIDR=X", "KRW/IDR", "Won Korea ke Rupiah", "Asia", MarketCategory.FOREX),
        SeedAsset("EURUSD=X", "EUR/USD", "Euro ke Dolar AS", "Major Pair", MarketCategory.FOREX),
        SeedAsset("GBPUSD=X", "GBP/USD", "Pound ke Dolar AS", "Major Pair", MarketCategory.FOREX),
        SeedAsset("USDJPY=X", "USD/JPY", "Dolar AS ke Yen", "Major Pair", MarketCategory.FOREX)
    )

    private val CRYPTO_ASSETS = listOf(
        SeedAsset("bitcoin", "BTC", "Bitcoin", "Crypto #1", MarketCategory.CRYPTO, "BTCUSDT"),
        SeedAsset("ethereum", "ETH", "Ethereum", "Smart Contract", MarketCategory.CRYPTO, "ETHUSDT"),
        SeedAsset("solana", "SOL", "Solana", "Layer 1", MarketCategory.CRYPTO, "SOLUSDT"),
        SeedAsset("binancecoin", "BNB", "BNB", "Exchange Coin", MarketCategory.CRYPTO, "BNBUSDT"),
        SeedAsset("ripple", "XRP", "XRP", "Pembayaran", MarketCategory.CRYPTO, "XRPUSDT"),
        SeedAsset("cardano", "ADA", "Cardano", "Layer 1", MarketCategory.CRYPTO, "ADAUSDT"),
        SeedAsset("dogecoin", "DOGE", "Dogecoin", "Meme Coin", MarketCategory.CRYPTO, "DOGEUSDT"),
        SeedAsset("tron", "TRX", "TRON", "Layer 1", MarketCategory.CRYPTO, "TRXUSDT"),
        SeedAsset("avalanche-2", "AVAX", "Avalanche", "Layer 1", MarketCategory.CRYPTO, "AVAXUSDT"),
        SeedAsset("chainlink", "LINK", "Chainlink", "Oracle", MarketCategory.CRYPTO, "LINKUSDT"),
        SeedAsset("polkadot", "DOT", "Polkadot", "Interop", MarketCategory.CRYPTO, "DOTUSDT"),
        SeedAsset("litecoin", "LTC", "Litecoin", "Payments", MarketCategory.CRYPTO, "LTCUSDT")
    )

    private val ALL_SEED_ASSETS: List<SeedAsset> = IDX_ASSETS + GLOBAL_ASSETS + FOREX_ASSETS + CRYPTO_ASSETS

    private fun httpGetString(urlStr: String, timeoutMs: Int = 9_000): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "Mozilla/5.0 (Android) HarmoniApp/1.0")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    suspend fun fetchUsdToIdrRate(): Double = withContext(Dispatchers.IO) {
        // Primary: Yahoo Finance USDIDR=X
        runCatching {
            val raw = httpGetString("https://query1.finance.yahoo.com/v8/finance/chart/USDIDR=X?range=1d&interval=1h")
            val meta = JSONObject(raw)
                .getJSONObject("chart")
                .getJSONArray("result")
                .getJSONObject(0)
                .getJSONObject("meta")
            val price = meta.optDouble("regularMarketPrice", 0.0)
            if (price > 1000.0) return@withContext price
        }
        // Fallback: Frankfurter
        runCatching {
            val raw = httpGetString("https://api.frankfurter.app/latest?from=USD&to=IDR")
            val rate = JSONObject(raw).getJSONObject("rates").optDouble("IDR", 0.0)
            if (rate > 1000.0) return@withContext rate
        }
        // Fallback: Open ExchangeRate API
        runCatching {
            val raw = httpGetString("https://open.er-api.com/v6/latest/USD")
            val rate = JSONObject(raw).getJSONObject("rates").optDouble("IDR", 0.0)
            if (rate > 1000.0) return@withContext rate
        }
        0.0
    }

    private fun parseYahooQuote(
        seed: SeedAsset,
        timeframe: MarketTimeframe,
        usdToIdr: Double
    ): MarketQuote? {
        val encoded = URLEncoder.encode(seed.symbol, "UTF-8")
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?range=${timeframe.yahooRange}&interval=${timeframe.yahooInterval}"
        val root = JSONObject(httpGetString(url))
        val result = root.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return null
        val meta = result.optJSONObject("meta") ?: return null

        val closesRaw = result.optJSONObject("indicators")
            ?.optJSONArray("quote")
            ?.optJSONObject(0)
            ?.optJSONArray("close")
        val spark = ArrayList<Float>()
        if (closesRaw != null) {
            for (i in 0 until closesRaw.length()) {
                if (!closesRaw.isNull(i)) {
                    val v = closesRaw.optDouble(i, Double.NaN)
                    if (!v.isNaN() && v > 0.0) spark.add(v.toFloat())
                }
            }
        }

        val price = meta.optDouble("regularMarketPrice", 0.0).takeIf { it > 0.0 }
            ?: spark.lastOrNull()?.toDouble()
            ?: return null
        val prevClose = when (timeframe) {
            MarketTimeframe.D1 -> meta.optDouble("previousClose", 0.0)
                .takeIf { it > 0.0 }
                ?: meta.optDouble("chartPreviousClose", 0.0)
            else -> meta.optDouble("chartPreviousClose", 0.0)
                .takeIf { it > 0.0 }
                ?: spark.firstOrNull()?.toDouble()
                ?: meta.optDouble("previousClose", 0.0)
        }.takeIf { it > 0.0 } ?: price

        val changeVal = price - prevClose
        val changePct = if (prevClose > 0.0) (changeVal / prevClose) * 100.0 else 0.0
        val currency = meta.optString("currency").ifBlank {
            when (seed.category) {
                MarketCategory.IDX -> "IDR"
                MarketCategory.FOREX -> seed.displayCode.substringAfter("/", "IDR")
                else -> "USD"
            }
        }
        val sampledSpark = downsample(spark, 36)

        return MarketQuote(
            id = seed.symbol,
            symbol = seed.symbol,
            displayCode = seed.displayCode,
            name = seed.name,
            subtitle = seed.subtitle,
            category = seed.category,
            price = price,
            previousClose = prevClose,
            changeValue = changeVal,
            changePercent = changePct,
            currency = currency,
            dayHigh = meta.optDouble("regularMarketDayHigh", 0.0),
            dayLow = meta.optDouble("regularMarketDayLow", 0.0),
            volume = meta.optDouble("regularMarketVolume", 0.0),
            week52High = meta.optDouble("fiftyTwoWeekHigh", 0.0),
            week52Low = meta.optDouble("fiftyTwoWeekLow", 0.0),
            sparkline = sampledSpark,
            usdToIdrRate = usdToIdr,
            updatedAtMillis = System.currentTimeMillis(),
            provider = "Yahoo Finance"
        )
    }

    private suspend fun fetchCryptoQuotes(
        ids: List<String>,
        timeframe: MarketTimeframe,
        usdToIdr: Double
    ): List<MarketQuote> = withContext(Dispatchers.IO) {
        val targetSeeds = CRYPTO_ASSETS.filter { it.symbol in ids }
        if (targetSeeds.isEmpty()) return@withContext emptyList()

        // Primary: CoinGecko Markets (includes 7d sparkline, market cap, logo)
        val cgResult = runCatching {
            val idsParam = targetSeeds.joinToString(",") { it.symbol }
            val url = "https://api.coingecko.com/api/v3/coins/markets?vs_currency=usd&ids=$idsParam&sparkline=true&price_change_percentage=24h,7d"
            val arr = JSONArray(httpGetString(url))
            val byId = targetSeeds.associateBy { it.symbol }
            val list = ArrayList<MarketQuote>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val id = obj.optString("id")
                val seed = byId[id] ?: continue
                val price = obj.optDouble("current_price", 0.0)
                if (price <= 0.0) continue
                val pct = when (timeframe) {
                    MarketTimeframe.D1 -> obj.optDouble("price_change_percentage_24h", 0.0)
                    else -> obj.optDouble("price_change_percentage_7d_in_currency", Double.NaN)
                        .takeIf { !it.isNaN() }
                        ?: obj.optDouble("price_change_percentage_24h", 0.0)
                }
                val prev = if (pct > -99.9) price / (1.0 + pct / 100.0) else price
                val sparkArr = obj.optJSONObject("sparkline_in_7d")?.optJSONArray("price")
                val spark = ArrayList<Float>()
                if (sparkArr != null) {
                    val startIdx = if (timeframe == MarketTimeframe.D1 && sparkArr.length() > 24) {
                        sparkArr.length() - 24
                    } else 0
                    for (s in startIdx until sparkArr.length()) {
                        val v = sparkArr.optDouble(s, Double.NaN)
                        if (!v.isNaN() && v > 0.0) spark.add(v.toFloat())
                    }
                }
                list.add(
                    MarketQuote(
                        id = seed.symbol,
                        symbol = seed.symbol,
                        displayCode = seed.displayCode,
                        name = seed.name,
                        subtitle = seed.subtitle,
                        category = MarketCategory.CRYPTO,
                        price = price,
                        previousClose = prev,
                        changeValue = price - prev,
                        changePercent = pct,
                        currency = "USD",
                        dayHigh = obj.optDouble("high_24h", 0.0),
                        dayLow = obj.optDouble("low_24h", 0.0),
                        volume = obj.optDouble("total_volume", 0.0),
                        marketCap = obj.optDouble("market_cap", 0.0),
                        sparkline = downsample(spark, 36),
                        logoUrl = obj.optString("image").takeIf { it.startsWith("http") }.orEmpty(),
                        usdToIdrRate = usdToIdr,
                        updatedAtMillis = System.currentTimeMillis(),
                        provider = "CoinGecko"
                    )
                )
            }
            list
        }.getOrNull()

        if (!cgResult.isNullOrEmpty()) return@withContext cgResult

        // Fallback: Binance 24hr Ticker (zero-key, very fast!)
        runCatching {
            val symbolsJson = targetSeeds
                .map { it.binanceSymbol }
                .filter { it.isNotBlank() }
                .joinToString(",", "[", "]") { "\"$it\"" }
            val encoded = URLEncoder.encode(symbolsJson, "UTF-8")
            val arr = JSONArray(httpGetString("https://api.binance.com/api/v3/ticker/24hr?symbols=$encoded"))
            val byBin = targetSeeds.associateBy { it.binanceSymbol }
            val list = ArrayList<MarketQuote>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val binSym = obj.optString("symbol")
                val seed = byBin[binSym] ?: continue
                val price = obj.optDouble("lastPrice", 0.0)
                if (price <= 0.0) continue
                val prev = obj.optDouble("prevClosePrice", price)
                val change = obj.optDouble("priceChange", price - prev)
                val pct = obj.optDouble("priceChangePercent", 0.0)
                list.add(
                    MarketQuote(
                        id = seed.symbol,
                        symbol = seed.symbol,
                        displayCode = seed.displayCode,
                        name = seed.name,
                        subtitle = seed.subtitle,
                        category = MarketCategory.CRYPTO,
                        price = price,
                        previousClose = prev,
                        changeValue = change,
                        changePercent = pct,
                        currency = "USD",
                        dayHigh = obj.optDouble("highPrice", 0.0),
                        dayLow = obj.optDouble("lowPrice", 0.0),
                        volume = obj.optDouble("quoteVolume", 0.0),
                        usdToIdrRate = usdToIdr,
                        updatedAtMillis = System.currentTimeMillis(),
                        provider = "Binance"
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    suspend fun fetchCategoryQuotes(
        category: MarketCategory,
        timeframe: MarketTimeframe,
        favoriteIds: Set<String> = emptySet()
    ): Result<MarketBatchResult> = withContext(Dispatchers.IO) {
        runCatching {
            val usdToIdr = fetchUsdToIdrRate()
            val seeds = when (category) {
                MarketCategory.IDX -> IDX_ASSETS
                MarketCategory.GLOBAL -> GLOBAL_ASSETS
                MarketCategory.FOREX -> FOREX_ASSETS
                MarketCategory.CRYPTO -> CRYPTO_ASSETS
                MarketCategory.FAVORITE -> ALL_SEED_ASSETS.filter { it.symbol in favoriteIds }
            }

            if (seeds.isEmpty()) {
                return@runCatching MarketBatchResult(emptyList(), usdToIdr, System.currentTimeMillis())
            }

            val cryptoSeeds = seeds.filter { it.category == MarketCategory.CRYPTO }
            val yahooSeeds = seeds.filter { it.category != MarketCategory.CRYPTO }

            val (yahooQuotes, cryptoQuotes) = coroutineScope {
                val yahooDef = async {
                    yahooSeeds.map { seed ->
                        async {
                            runCatching { parseYahooQuote(seed, timeframe, usdToIdr) }.getOrNull()
                        }
                    }.awaitAll().filterNotNull()
                }
                val cryptoDef = async {
                    if (cryptoSeeds.isNotEmpty()) {
                        fetchCryptoQuotes(cryptoSeeds.map { it.symbol }, timeframe, usdToIdr)
                    } else emptyList()
                }
                yahooDef.await() to cryptoDef.await()
            }

            val merged = yahooQuotes + cryptoQuotes
            // Preserve curated seed order
            val orderMap = seeds.mapIndexed { idx, s -> s.symbol to idx }.toMap()
            val ordered = merged.sortedBy { orderMap[it.id] ?: Int.MAX_VALUE }

            MarketBatchResult(
                quotes = ordered,
                usdToIdr = usdToIdr,
                syncedAtMillis = System.currentTimeMillis()
            )
        }
    }

    suspend fun searchCustomTicker(
        query: String,
        timeframe: MarketTimeframe,
        usdToIdr: Double
    ): Result<MarketQuote?> = withContext(Dispatchers.IO) {
        runCatching {
            val q = query.trim().uppercase(Locale.US)
            if (q.isBlank()) return@runCatching null
            val existingSeed = ALL_SEED_ASSETS.firstOrNull {
                it.symbol.equals(q, true) || it.displayCode.equals(q, true) || it.name.contains(q, true)
            }
            if (existingSeed != null) {
                return@runCatching if (existingSeed.category == MarketCategory.CRYPTO) {
                    fetchCryptoQuotes(listOf(existingSeed.symbol), timeframe, usdToIdr).firstOrNull()
                } else {
                    parseYahooQuote(existingSeed, timeframe, usdToIdr)
                }
            }
            val inferredCategory = when {
                q.endsWith("=X") -> MarketCategory.FOREX
                q.endsWith(".JK") || q == "^JKSE" -> MarketCategory.IDX
                else -> MarketCategory.GLOBAL
            }
            val customSeed = SeedAsset(
                symbol = q,
                displayCode = q.removeSuffix(".JK").removeSuffix("=X"),
                name = q,
                subtitle = if (inferredCategory == MarketCategory.FOREX) "Valas Kustom" else "Pencarian Ticker",
                category = inferredCategory
            )
            parseYahooQuote(customSeed, timeframe, usdToIdr)
        }
    }

    suspend fun fetchDetailChart(
        quote: MarketQuote,
        timeframe: MarketTimeframe
    ): Result<List<MarketChartPoint>> = withContext(Dispatchers.IO) {
        runCatching {
            if (quote.category == MarketCategory.CRYPTO) {
                val url = "https://api.coingecko.com/api/v3/coins/${quote.symbol}/market_chart?vs_currency=usd&days=${timeframe.cgDays}"
                val root = JSONObject(httpGetString(url))
                val prices = root.optJSONArray("prices") ?: JSONArray()
                val rawPoints = ArrayList<MarketChartPoint>(prices.length())
                for (i in 0 until prices.length()) {
                    val pair = prices.optJSONArray(i) ?: continue
                    val ts = pair.optLong(0, 0L)
                    val p = pair.optDouble(1, Double.NaN)
                    if (ts > 0L && !p.isNaN() && p > 0.0) {
                        rawPoints.add(MarketChartPoint(ts, p))
                    }
                }
                downsamplePoints(rawPoints, 90)
            } else {
                val encoded = URLEncoder.encode(quote.symbol, "UTF-8")
                val url = "https://query1.finance.yahoo.com/v8/finance/chart/$encoded?range=${timeframe.yahooRange}&interval=${timeframe.yahooInterval}"
                val root = JSONObject(httpGetString(url))
                val res = root.optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0)
                    ?: return@runCatching emptyList()
                val tsArr = res.optJSONArray("timestamp") ?: JSONArray()
                val closeArr = res.optJSONObject("indicators")
                    ?.optJSONArray("quote")
                    ?.optJSONObject(0)
                    ?.optJSONArray("close")
                    ?: JSONArray()
                val len = minOf(tsArr.length(), closeArr.length())
                val rawPoints = ArrayList<MarketChartPoint>(len)
                for (i in 0 until len) {
                    if (closeArr.isNull(i)) continue
                    val tsSec = tsArr.optLong(i, 0L)
                    val p = closeArr.optDouble(i, Double.NaN)
                    if (tsSec > 0L && !p.isNaN() && p > 0.0) {
                        rawPoints.add(MarketChartPoint(tsSec * 1000L, p))
                    }
                }
                downsamplePoints(rawPoints, 90)
            }
        }
    }

    suspend fun loadLogo(url: String): ImageBitmap? {
        if (url.isBlank()) return null
        logoCache.get(url)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 6_000
                    readTimeout = 6_000
                    setRequestProperty("User-Agent", "Mozilla/5.0 (Android) HarmoniApp/1.0")
                }
                try {
                    if (conn.responseCode !in 200..299) return@runCatching null
                    val bytes = conn.inputStream.use { it.readBytes() }
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return@runCatching null
                    val img = bmp.asImageBitmap()
                    logoCache.put(url, img)
                    img
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
    }

    private fun downsample(input: List<Float>, maxPoints: Int): List<Float> {
        if (input.size <= maxPoints || maxPoints < 2) return input
        val step = (input.size - 1).toFloat() / (maxPoints - 1)
        return (0 until maxPoints).map { idx ->
            input[(idx * step).toInt().coerceIn(0, input.lastIndex)]
        }
    }

    private fun downsamplePoints(input: List<MarketChartPoint>, maxPoints: Int): List<MarketChartPoint> {
        if (input.size <= maxPoints || maxPoints < 2) return input
        val step = (input.size - 1).toFloat() / (maxPoints - 1)
        return (0 until maxPoints).map { idx ->
            input[(idx * step).toInt().coerceIn(0, input.lastIndex)]
        }
    }

    fun formatPrice(
        price: Double,
        currency: String,
        convertUsdToIdr: Boolean = false,
        usdToIdrRate: Double = 0.0
    ): String {
        if (convertUsdToIdr && currency.equals("USD", true) && usdToIdrRate > 0.0) {
            val idrVal = price * usdToIdrRate
            return "Rp ${DecimalFormat("#,##0", DecimalFormatSymbols(idLocale)).format(idrVal)}"
        }
        return when {
            currency.equals("IDR", true) -> {
                val pattern = if (price < 100.0) "#,##0.##" else "#,##0"
                "Rp ${DecimalFormat(pattern, DecimalFormatSymbols(idLocale)).format(price)}"
            }
            currency.equals("USD", true) -> {
                val pattern = when {
                    price >= 100.0 -> "#,##0.00"
                    price >= 1.0 -> "#,##0.000"
                    else -> "#,##0.0000"
                }
                "$${DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).format(price)}"
            }
            else -> {
                val pattern = if (price >= 10.0) "#,##0.00" else "#,##0.0000"
                "${DecimalFormat(pattern, DecimalFormatSymbols(Locale.US)).format(price)} $currency"
            }
        }
    }

    fun formatPercent(pct: Double): String {
        val sign = if (pct > 0.0) "+" else ""
        return "$sign${String.format(Locale.US, "%.2f", pct)}%"
    }

    fun formatCompact(value: Double, currency: String): String {
        if (value <= 0.0) return "-"
        val prefix = when {
            currency.equals("IDR", true) -> "Rp "
            currency.equals("USD", true) -> "$"
            else -> ""
        }
        val absVal = abs(value)
        val formatted = when {
            absVal >= 1_000_000_000_000.0 -> String.format(Locale.US, "%.2fT", value / 1_000_000_000_000.0)
            absVal >= 1_000_000_000.0 -> String.format(Locale.US, "%.2fB", value / 1_000_000_000.0)
            absVal >= 1_000_000.0 -> String.format(Locale.US, "%.2fM", value / 1_000_000.0)
            absVal >= 1_000.0 -> String.format(Locale.US, "%.1fK", value / 1_000.0)
            else -> String.format(Locale.US, "%.0f", value)
        }
        return "$prefix$formatted"
    }

    fun formatChartTimestamp(millis: Long, timeframe: MarketTimeframe): String {
        if (millis <= 0L) return ""
        val pattern = when (timeframe) {
            MarketTimeframe.D1 -> "HH:mm"
            MarketTimeframe.D7 -> "EEE HH:mm"
            else -> "d MMM yyyy"
        }
        return SimpleDateFormat(pattern, idLocale).format(Date(millis))
    }

    fun formatClock(millis: Long): String {
        if (millis <= 0L) return ""
        return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(millis))
    }
}

object MarketWatchlistStore {
    private const val PREF_NAME = "harmoni_market_watchlist"
    private const val KEY_IDS = "favorite_ids"
    private val DEFAULT_IDS = setOf("^JKSE", "BBCA.JK", "USDIDR=X", "bitcoin", "ethereum", "NVDA")

    private val _favorites = MutableStateFlow<Set<String>>(emptySet())
    val favorites: StateFlow<Set<String>> = _favorites.asStateFlow()

    @Volatile
    private var loaded = false

    fun ensureLoaded(context: Context): Set<String> {
        if (!loaded) {
            val prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            val saved = prefs.getStringSet(KEY_IDS, null)
            _favorites.value = if (saved == null) DEFAULT_IDS else HashSet(saved)
            loaded = true
        }
        return _favorites.value
    }

    fun toggleFavorite(context: Context, id: String): Boolean {
        val current = HashSet(ensureLoaded(context))
        val added = if (current.contains(id)) {
            current.remove(id)
            false
        } else {
            current.add(id)
            true
        }
        _favorites.value = current
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(KEY_IDS, current)
            .apply()
        return added
    }
}
