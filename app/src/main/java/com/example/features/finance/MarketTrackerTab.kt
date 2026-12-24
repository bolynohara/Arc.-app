package com.example.features.finance

import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CurrencyExchange
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.market.MarketCategory
import com.example.core.market.MarketEngine
import com.example.core.market.MarketQuote
import com.example.core.market.MarketTimeframe
import com.example.core.market.MarketWatchlistStore
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.IncomeEmerald
import com.example.ui.theme.LiquidGlassBadge
import com.example.ui.theme.LiquidGlassCard
import com.example.ui.theme.WarningAmber
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

@Composable
fun MarketTrackerTab(bottomPadding: Dp) {
    val cs = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val favorites by MarketWatchlistStore.favorites.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { MarketWatchlistStore.ensureLoaded(context) }

    var selectedCategory by remember { mutableStateOf(MarketCategory.FAVORITE) }
    var selectedTimeframe by remember { mutableStateOf(MarketTimeframe.D1) }
    var sortMode by remember { mutableIntStateOf(0) } // 0 = Default, 1 = Naik, 2 = Turun, 3 = A-Z
    var convertUsdToIdr by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var refreshCounter by remember { mutableIntStateOf(0) }

    var quotes by remember { mutableStateOf<List<MarketQuote>>(emptyList()) }
    var usdToIdr by remember { mutableStateOf(0.0) }
    var lastUpdatedMillis by remember { mutableStateOf(0L) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isSearchingTicker by remember { mutableStateOf(false) }
    var activeDetailQuote by remember { mutableStateOf<MarketQuote?>(null) }

    LaunchedEffect(selectedCategory, selectedTimeframe, refreshCounter, favorites) {
        isLoading = quotes.isEmpty() || refreshCounter > 0
        errorMsg = null
        val favs = MarketWatchlistStore.ensureLoaded(context)
        MarketEngine.fetchCategoryQuotes(selectedCategory, selectedTimeframe, favs)
            .onSuccess { batch ->
                quotes = batch.quotes
                if (batch.usdToIdr > 0.0) usdToIdr = batch.usdToIdr
                lastUpdatedMillis = batch.syncedAtMillis
                errorMsg = null
            }
            .onFailure { err ->
                if (quotes.isEmpty()) errorMsg = err.message ?: "Gagal memuat data pasar"
            }
        isLoading = false
    }

    // Live auto-refresh every 30 seconds
    LaunchedEffect(selectedCategory, selectedTimeframe, favorites) {
        while (true) {
            delay(30_000L)
            val favs = MarketWatchlistStore.ensureLoaded(context)
            MarketEngine.fetchCategoryQuotes(selectedCategory, selectedTimeframe, favs)
                .onSuccess { batch ->
                    if (batch.quotes.isNotEmpty()) {
                        quotes = batch.quotes
                        if (batch.usdToIdr > 0.0) usdToIdr = batch.usdToIdr
                        lastUpdatedMillis = batch.syncedAtMillis
                    }
                }
        }
    }

    val filteredQuotes = remember(quotes, searchQuery, sortMode) {
        val q = searchQuery.trim()
        val matched = if (q.isEmpty()) quotes else {
            quotes.filter {
                it.displayCode.contains(q, true) ||
                    it.name.contains(q, true) ||
                    it.symbol.contains(q, true) ||
                    it.subtitle.contains(q, true)
            }
        }
        when (sortMode) {
            1 -> matched.sortedByDescending { it.changePercent }
            2 -> matched.sortedBy { it.changePercent }
            3 -> matched.sortedBy { it.displayCode }
            else -> matched
        }
    }

    val gainersCount = remember(quotes) { quotes.count { it.changePercent > 0.0 } }
    val losersCount = remember(quotes) { quotes.count { it.changePercent < 0.0 } }
    val topGainer = remember(quotes) { quotes.maxByOrNull { it.changePercent }?.takeIf { it.changePercent > 0.0 } }
    val topLoser = remember(quotes) { quotes.minByOrNull { it.changePercent }?.takeIf { it.changePercent < 0.0 } }

    fun performCustomTickerLookup() {
        val q = searchQuery.trim()
        if (q.isBlank()) return
        scope.launch {
            isSearchingTicker = true
            MarketEngine.searchCustomTicker(q, selectedTimeframe, usdToIdr)
                .onSuccess { found ->
                    if (found != null) {
                        activeDetailQuote = found
                    } else {
                        Toast.makeText(context, "Ticker '$q' tidak ditemukan", Toast.LENGTH_SHORT).show()
                    }
                }
                .onFailure {
                    Toast.makeText(context, "Gagal mencari ticker '$q'", Toast.LENGTH_SHORT).show()
                }
            isSearchingTicker = false
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPadding + 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Hero Market Pulse Card (with Search & Refresh neatly in header)
        item {
            MarketPulseHeroCard(
                category = selectedCategory,
                gainers = gainersCount,
                losers = losersCount,
                usdToIdr = usdToIdr,
                topGainer = topGainer,
                topLoser = topLoser,
                lastUpdatedMillis = lastUpdatedMillis,
                showSearch = showSearch,
                onToggleSearch = {
                    showSearch = !showSearch
                    if (!showSearch) searchQuery = ""
                },
                onRefresh = { refreshCounter++ },
                onSelectQuote = { activeDetailQuote = it }
            )
        }

        // Clean full-width 5-category bar: Favorit | IDX | Global | Valas | Crypto
        item {
            MarketCategoryBar(
                selected = selectedCategory,
                favoriteCount = favorites.size,
                onSelect = { cat ->
                    if (selectedCategory != cat) {
                        quotes = emptyList()
                        selectedCategory = cat
                    }
                }
            )
        }

        // Optional search bar with live custom ticker lookup
        if (showSearch) {
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Cari kode (mis. BBCA, BTC, TSM, EURIDR=X)") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (isSearchingTicker) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else if (searchQuery.isNotBlank()) {
                            IconButton(
                                onClick = { performCustomTickerLookup() },
                                modifier = Modifier.testTag("market_search_go_btn")
                            ) {
                                Icon(Icons.Rounded.ShowChart, contentDescription = "Buka grafik ticker")
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { performCustomTickerLookup() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("market_search_input")
                )
            }
        }

        // Tidy Timeframe + Currency + Sort toolbar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(cs.surfaceVariant.copy(alpha = 0.4f))
                            .border(1.dp, cs.outlineVariant.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        MarketTimeframe.entries.forEach { tf ->
                            val isSelected = selectedTimeframe == tf
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) cs.primary.copy(alpha = 0.18f) else Color.Transparent)
                                    .border(
                                        width = if (isSelected) 1.dp else 0.dp,
                                        color = if (isSelected) cs.primary.copy(alpha = 0.45f) else Color.Transparent,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedTimeframe = tf }
                                    .padding(vertical = 7.dp)
                                    .testTag("market_tf_${tf.name}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = tf.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) cs.primary else cs.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    FilterChip(
                        selected = convertUsdToIdr,
                        onClick = { convertUsdToIdr = !convertUsdToIdr },
                        leadingIcon = {
                            Icon(Icons.Rounded.CurrencyExchange, contentDescription = null, modifier = Modifier.size(15.dp))
                        },
                        label = { Text(if (convertUsdToIdr) "IDR" else "USD", maxLines = 1) },
                        modifier = Modifier.testTag("market_currency_toggle")
                    )
                }

                // Balanced 4-way sort pills
                val sorts = remember { listOf("Default", "Naik", "Turun", "A–Z") }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    sorts.forEachIndexed { idx, label ->
                        val isSelected = sortMode == idx
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSelected) cs.primary.copy(alpha = 0.15f) else cs.surfaceVariant.copy(alpha = 0.28f))
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { sortMode = idx }
                                .padding(vertical = 6.dp)
                                .testTag("market_sort_$idx"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) cs.primary else cs.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }

        // Body list
        when {
            isLoading -> {
                item {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 28.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(30.dp), strokeWidth = 3.dp)
                            Text(
                                text = "Memuat pergerakan ${selectedCategory.label}...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            errorMsg != null -> {
                item {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 24.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.WifiOff, contentDescription = null, tint = cs.primary, modifier = Modifier.size(34.dp))
                            Text("Tidak dapat memuat data pasar", style = MaterialTheme.typography.titleMedium, color = cs.onSurface)
                            Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                            Button(onClick = { refreshCounter++ }) {
                                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Muat Ulang")
                            }
                        }
                    }
                }
            }
            filteredQuotes.isEmpty() -> {
                item {
                    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 24.dp) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.ShowChart, contentDescription = null, tint = cs.primary, modifier = Modifier.size(34.dp))
                            Text(
                                text = if (selectedCategory == MarketCategory.FAVORITE && searchQuery.isBlank()) {
                                    "Belum ada aset favorit"
                                } else {
                                    "Aset tidak ditemukan"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = cs.onSurface
                            )
                            Text(
                                text = if (searchQuery.isNotBlank()) {
                                    "Tekan ikon grafik di kotak pencarian untuk mencari kode ticker langsung (mis. BRIS.JK atau TSLA)."
                                } else {
                                    "Ketuk ikon bintang pada saham, mata uang, atau crypto untuk menyimpannya di sini."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
            else -> {
                items(filteredQuotes, key = { it.id }) { quote ->
                    MarketQuoteCard(
                        quote = quote,
                        convertUsdToIdr = convertUsdToIdr,
                        isFavorite = favorites.contains(quote.id),
                        onToggleFavorite = {
                            val added = MarketWatchlistStore.toggleFavorite(context, quote.id)
                            Toast.makeText(
                                context,
                                if (added) "${quote.displayCode} ditambahkan ke favorit" else "${quote.displayCode} dihapus dari favorit",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        onClick = { activeDetailQuote = quote }
                    )
                }
            }
        }
    }

    activeDetailQuote?.let { quote ->
        MarketDetailDialog(
            quote = quote,
            initialTimeframe = selectedTimeframe,
            convertUsdToIdr = convertUsdToIdr,
            isFavorite = favorites.contains(quote.id),
            onToggleFavorite = {
                MarketWatchlistStore.toggleFavorite(context, quote.id)
            },
            onDismiss = { activeDetailQuote = null }
        )
    }
}

@Composable
private fun MarketCategoryBar(
    selected: MarketCategory,
    favoriteCount: Int,
    onSelect: (MarketCategory) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cs.surfaceVariant.copy(alpha = 0.42f))
            .border(1.dp, cs.outlineVariant.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        MarketCategory.entries.forEach { cat ->
            val isSelected = selected == cat
            val accent = if (cat == MarketCategory.FAVORITE && isSelected) WarningAmber else cs.primary
            val shortLabel = when (cat) {
                MarketCategory.FAVORITE -> if (favoriteCount > 0) "Fav ($favoriteCount)" else "Fav"
                else -> cat.label
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isSelected) accent.copy(alpha = 0.16f) else Color.Transparent)
                    .border(
                        width = if (isSelected) 1.dp else 0.dp,
                        color = if (isSelected) accent.copy(alpha = 0.48f) else Color.Transparent,
                        shape = RoundedCornerShape(12.dp)
                    )
                    .clickable { onSelect(cat) }
                    .padding(horizontal = 2.dp, vertical = 8.dp)
                    .testTag("market_cat_${cat.name}"),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                val dotColor = when (cat) {
                    MarketCategory.FAVORITE -> WarningAmber
                    MarketCategory.IDX -> cs.primary
                    MarketCategory.GLOBAL -> cs.secondary
                    MarketCategory.FOREX -> IncomeEmerald
                    MarketCategory.CRYPTO -> cs.tertiary
                }
                Box(
                    modifier = Modifier
                        .size(if (isSelected) 6.dp else 4.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) dotColor else dotColor.copy(alpha = 0.4f))
                )
                Text(
                    text = shortLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = if (isSelected) cs.onSurface else cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MarketPulseHeroCard(
    category: MarketCategory,
    gainers: Int,
    losers: Int,
    usdToIdr: Double,
    topGainer: MarketQuote?,
    topLoser: MarketQuote?,
    lastUpdatedMillis: Long,
    showSearch: Boolean,
    onToggleSearch: () -> Unit,
    onRefresh: () -> Unit,
    onSelectQuote: (MarketQuote) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val total = (gainers + losers).coerceAtLeast(1)
    val gainFraction = (gainers.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    val idFmt = remember { DecimalFormat("#,##0", DecimalFormatSymbols(Locale.forLanguageTag("id-ID"))) }

    LiquidGlassCard(modifier = Modifier.fillMaxWidth(), padding = 14.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Pantau Pasar • ${category.label}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = cs.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (usdToIdr > 0.0) {
                            LiquidGlassBadge(
                                text = "USD Rp ${idFmt.format(usdToIdr)}",
                                color = cs.primary
                            )
                        }
                    }
                    Text(
                        text = if (lastUpdatedMillis > 0L) {
                            "Update ${MarketEngine.formatClock(lastUpdatedMillis)} • auto 30 dtk"
                        } else {
                            "Saham IDX, Global, Valas & Crypto"
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = cs.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleSearch,
                        modifier = Modifier.testTag("market_search_toggle")
                    ) {
                        Icon(
                            if (showSearch) Icons.Rounded.Close else Icons.Rounded.Search,
                            contentDescription = "Cari saham, mata uang, atau crypto",
                            tint = cs.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.testTag("market_refresh_btn")
                    ) {
                        Icon(
                            Icons.Rounded.Refresh,
                            contentDescription = "Muat ulang harga pasar",
                            tint = cs.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            // Market breadth bar (Naik vs Turun)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Naik: $gainers", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = IncomeEmerald)
                    Text("Turun: $losers", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = ExpenseRose)
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(CircleShape)
                        .background(cs.onSurface.copy(alpha = 0.08f))
                ) {
                    if (gainers > 0) {
                        Box(
                            modifier = Modifier
                                .weight(gainFraction.coerceAtLeast(0.05f))
                                .fillMaxSize()
                                .background(IncomeEmerald)
                        )
                    }
                    if (losers > 0) {
                        Box(
                            modifier = Modifier
                                .weight((1f - gainFraction).coerceAtLeast(0.05f))
                                .fillMaxSize()
                                .background(ExpenseRose)
                        )
                    }
                }
            }

            if (topGainer != null || topLoser != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (topGainer != null) {
                        MoverHighlightPill(
                            quote = topGainer,
                            isGainer = true,
                            onClick = { onSelectQuote(topGainer) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (topLoser != null) {
                        MoverHighlightPill(
                            quote = topLoser,
                            isGainer = false,
                            onClick = { onSelectQuote(topLoser) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoverHighlightPill(
    quote: MarketQuote,
    isGainer: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = if (isGainer) IncomeEmerald else ExpenseRose
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.12f))
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = if (isGainer) Icons.Rounded.TrendingUp else Icons.Rounded.TrendingDown,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(16.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = quote.displayCode,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = MarketEngine.formatPercent(quote.changePercent),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun MarketQuoteCard(
    quote: MarketQuote,
    convertUsdToIdr: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isUp = quote.changePercent >= 0.0
    val trendColor = if (isUp) IncomeEmerald else ExpenseRose

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("market_card_${quote.displayCode}"),
        padding = 10.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Asset Emblem
            MarketEmblem(quote = quote)

            // Name & Code
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = quote.displayCode,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface,
                        maxLines = 1
                    )
                    Text(
                        text = quote.category.label,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                        color = cs.onSurfaceVariant,
                        maxLines = 1
                    )
                }
                Text(
                    text = quote.name,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Mini Sparkline
            if (quote.sparkline.size >= 2) {
                MiniSparkline(
                    values = quote.sparkline,
                    lineColor = trendColor,
                    modifier = Modifier
                        .width(56.dp)
                        .height(30.dp)
                )
            }

            // Price + % Badge
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = MarketEngine.formatPrice(
                        price = quote.price,
                        currency = quote.currency,
                        convertUsdToIdr = convertUsdToIdr,
                        usdToIdrRate = quote.usdToIdrRate
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = cs.onSurface,
                    maxLines = 1
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(trendColor.copy(alpha = 0.14f))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Icon(
                            imageVector = if (isUp) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                            contentDescription = null,
                            tint = trendColor,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = MarketEngine.formatPercent(quote.changePercent),
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                            fontWeight = FontWeight.Bold,
                            color = trendColor,
                            maxLines = 1
                        )
                    }
                }
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.testTag("market_fav_${quote.displayCode}")
            ) {
                Icon(
                    imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = if (isFavorite) "Hapus ${quote.displayCode} dari favorit" else "Favoritkan ${quote.displayCode}",
                    tint = if (isFavorite) WarningAmber else cs.onSurfaceVariant.copy(alpha = 0.65f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MarketEmblem(quote: MarketQuote) {
    val cs = MaterialTheme.colorScheme
    val logo by produceState<ImageBitmap?>(initialValue = null, key1 = quote.logoUrl) {
        value = MarketEngine.loadLogo(quote.logoUrl)
    }
    val badgeColor = when (quote.category) {
        MarketCategory.IDX -> cs.primary
        MarketCategory.GLOBAL -> cs.secondary
        MarketCategory.FOREX -> WarningAmber
        MarketCategory.CRYPTO -> cs.tertiary
        MarketCategory.FAVORITE -> cs.primary
    }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (logo != null) Color.White.copy(alpha = 0.95f) else badgeColor.copy(alpha = 0.16f))
            .border(
                width = 0.9.dp,
                color = if (logo != null) cs.outlineVariant.copy(alpha = 0.30f) else badgeColor.copy(alpha = 0.35f),
                shape = CircleShape
            )
            .padding(if (logo != null) 4.dp else 0.dp),
        contentAlignment = Alignment.Center
    ) {
        if (logo != null) {
            Image(
                bitmap = logo!!,
                contentDescription = "Logo ${quote.name}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Text(
                text = quote.displayCode.take(3),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
                fontWeight = FontWeight.Bold,
                color = badgeColor,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun MiniSparkline(
    values: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (values.size < 2) return@Canvas
        val minV = values.minOrNull() ?: return@Canvas
        val maxV = values.maxOrNull() ?: return@Canvas
        val span = (maxV - minV).takeIf { it > 0f } ?: 1f
        val w = size.width
        val h = size.height
        val stepX = w / (values.size - 1)
        val pad = 2f
        val drawH = (h - pad * 2f).coerceAtLeast(1f)

        val linePath = Path()
        val fillPath = Path()
        values.forEachIndexed { idx, v ->
            val x = idx * stepX
            val y = pad + drawH * (1f - (v - minV) / span)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(w, h)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                listOf(lineColor.copy(alpha = 0.25f), Color.Transparent)
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}
