package com.example.features.finance

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.market.MarketCategory
import com.example.core.market.MarketChartPoint
import com.example.core.market.MarketEngine
import com.example.core.market.MarketQuote
import com.example.core.market.MarketTimeframe
import com.example.ui.theme.ExpenseRose
import com.example.ui.theme.IncomeEmerald
import com.example.ui.theme.LiquidGlassBadge
import com.example.ui.theme.WarningAmber
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun MarketDetailDialog(
    quote: MarketQuote,
    initialTimeframe: MarketTimeframe,
    convertUsdToIdr: Boolean,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onDismiss: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    var activeTf by remember(quote.id) { mutableStateOf(initialTimeframe) }
    var chartPoints by remember(quote.id, activeTf) { mutableStateOf<List<MarketChartPoint>>(emptyList()) }
    var isLoadingChart by remember(quote.id, activeTf) { mutableStateOf(true) }
    var scrubbedIndex by remember(quote.id, activeTf) { mutableStateOf<Int?>(null) }

    LaunchedEffect(quote.id, activeTf) {
        isLoadingChart = true
        scrubbedIndex = null
        MarketEngine.fetchDetailChart(quote, activeTf)
            .onSuccess { chartPoints = it }
            .onFailure { chartPoints = emptyList() }
        isLoadingChart = false
    }

    val effectiveChangePct = remember(chartPoints, quote) {
        if (chartPoints.size >= 2 && chartPoints.first().price > 0.0) {
            ((chartPoints.last().price - chartPoints.first().price) / chartPoints.first().price) * 100.0
        } else {
            quote.changePercent
        }
    }
    val trendColor = if (effectiveChangePct >= 0.0) IncomeEmerald else ExpenseRose
    val activePoint = scrubbedIndex?.let { chartPoints.getOrNull(it) }
    val displayPrice = activePoint?.price ?: quote.price
    val displayTimestamp = activePoint?.let { MarketEngine.formatChartTimestamp(it.timestampMillis, activeTf) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            shape = RoundedCornerShape(24.dp),
            color = cs.surface,
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = quote.displayCode,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurface
                            )
                            LiquidGlassBadge(text = quote.category.label, color = cs.primary)
                        }
                        Text(
                            text = "${quote.name} • ${quote.provider}",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleFavorite,
                            modifier = Modifier.testTag("market_detail_fav_btn")
                        ) {
                            Icon(
                                imageVector = if (isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = if (isFavorite) "Hapus dari favorit" else "Tambahkan ke favorit",
                                tint = if (isFavorite) WarningAmber else cs.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("market_detail_close_btn")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Tutup detail pasar")
                        }
                    }
                }

                // Price + Change
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = MarketEngine.formatPrice(
                            price = displayPrice,
                            currency = quote.currency,
                            convertUsdToIdr = convertUsdToIdr,
                            usdToIdrRate = quote.usdToIdrRate
                        ),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = cs.onSurface
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(trendColor.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = if (effectiveChangePct >= 0.0) Icons.Rounded.ArrowUpward else Icons.Rounded.ArrowDownward,
                                    contentDescription = null,
                                    tint = trendColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = MarketEngine.formatPercent(effectiveChangePct),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = trendColor
                                )
                            }
                        }
                        Text(
                            text = if (!displayTimestamp.isNullOrBlank()) displayTimestamp else "Periode ${activeTf.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }

                // Timeframe chips
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MarketTimeframe.entries.forEach { tf ->
                        FilterChip(
                            selected = activeTf == tf,
                            onClick = { activeTf = tf },
                            label = { Text(tf.label, maxLines = 1) },
                            modifier = Modifier.testTag("market_detail_tf_${tf.name}")
                        )
                    }
                }

                // Interactive chart canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(190.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(cs.surfaceVariant.copy(alpha = 0.35f))
                        .border(1.dp, cs.outlineVariant.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .padding(10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isLoadingChart -> CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                        chartPoints.size < 2 -> {
                            Text(
                                text = "Grafik periode ini belum tersedia.",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                        else -> {
                            InteractivePriceChart(
                                points = chartPoints,
                                lineColor = trendColor,
                                scrubbedIndex = scrubbedIndex,
                                onScrubIndexChange = { scrubbedIndex = it },
                                modifier = Modifier.fillMaxWidth().height(170.dp)
                            )
                        }
                    }
                }
                if (chartPoints.size >= 2) {
                    Text(
                        text = "Geser grafik untuk melihat harga historis per titik waktu.",
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = cs.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = cs.outlineVariant.copy(alpha = 0.25f))

                // Key Metrics Grid
                val fmt = { v: Double ->
                    if (v > 0.0) MarketEngine.formatPrice(v, quote.currency, convertUsdToIdr, quote.usdToIdrRate) else "-"
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Tertinggi", fmt(quote.dayHigh), Modifier.weight(1f))
                        MetricTile("Terendah", fmt(quote.dayLow), Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MetricTile("Penutupan Lalu", fmt(quote.previousClose), Modifier.weight(1f))
                        MetricTile(
                            label = if (quote.marketCap > 0.0) "Kapitalisasi" else "Volume",
                            value = if (quote.marketCap > 0.0) {
                                MarketEngine.formatCompact(quote.marketCap, quote.currency)
                            } else {
                                MarketEngine.formatCompact(quote.volume, "")
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (quote.week52High > quote.week52Low && quote.week52Low > 0.0) {
                        val frac = ((quote.price - quote.week52Low) / (quote.week52High - quote.week52Low))
                            .coerceIn(0.0, 1.0)
                            .toFloat()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.surfaceVariant.copy(alpha = 0.4f))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Rentang 52 Minggu", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                                    .background(cs.onSurface.copy(alpha = 0.1f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac.coerceAtLeast(0.03f))
                                        .height(6.dp)
                                        .clip(CircleShape)
                                        .background(trendColor)
                                )
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(fmt(quote.week52Low), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                                Text(fmt(quote.week52High), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    // Quick conversion preview for Forex pairs
                    if (quote.category == MarketCategory.FOREX) {
                        val base = quote.displayCode.substringBefore("/")
                        val target = quote.displayCode.substringAfter("/", "IDR")
                        val idLocale = Locale.forLanguageTag("id-ID")
                        val df = DecimalFormat(if (quote.price >= 100.0) "#,##0" else "#,##0.00", DecimalFormatSymbols(idLocale))
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.primary.copy(alpha = 0.08f))
                                .border(1.dp, cs.primary.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("Konversi Cepat ($base → $target)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = cs.primary)
                            listOf(1, 10, 100).forEach { unit ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("$unit $base", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                                    Text("${df.format(unit * quote.price)} $target", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = cs.onSurface)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surfaceVariant.copy(alpha = 0.42f))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp), color = cs.onSurfaceVariant)
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun InteractivePriceChart(
    points: List<MarketChartPoint>,
    lineColor: Color,
    scrubbedIndex: Int?,
    onScrubIndexChange: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val minP = remember(points) { points.minOf { it.price } }
    val maxP = remember(points) { points.maxOf { it.price } }
    val span = (maxP - minP).takeIf { it > 0.0 } ?: 1.0

    Canvas(
        modifier = modifier
            .pointerInput(points) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val idx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                    onScrubIndexChange(idx)
                }
            }
            .pointerInput(points) {
                detectHorizontalDragGestures(
                    onDragEnd = { onScrubIndexChange(null) },
                    onDragCancel = { onScrubIndexChange(null) }
                ) { change, _ ->
                    val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val idx = (frac * (points.size - 1)).roundToInt().coerceIn(0, points.lastIndex)
                    onScrubIndexChange(idx)
                }
            }
    ) {
        val w = size.width
        val h = size.height
        val padY = 12f
        val drawH = (h - padY * 2f).coerceAtLeast(1f)
        val stepX = if (points.size > 1) w / (points.size - 1) else w

        // Subtle horizontal guide lines
        for (i in 0..2) {
            val gy = padY + drawH * (i / 2f)
            drawLine(
                color = cs.outlineVariant.copy(alpha = 0.25f),
                start = Offset(0f, gy),
                end = Offset(w, gy),
                strokeWidth = 1f
            )
        }

        val linePath = Path()
        val fillPath = Path()
        points.forEachIndexed { i, pt ->
            val x = i * stepX
            val y = padY + drawH * (1f - ((pt.price - minP) / span).toFloat())
            if (i == 0) {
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
                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.0f))
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        scrubbedIndex?.let { idx ->
            val safeIdx = idx.coerceIn(0, points.lastIndex)
            val sx = safeIdx * stepX
            val sy = padY + drawH * (1f - ((points[safeIdx].price - minP) / span).toFloat())
            drawLine(
                color = cs.onSurface.copy(alpha = 0.65f),
                start = Offset(sx, 0f),
                end = Offset(sx, h),
                strokeWidth = 2f
            )
            drawCircle(color = cs.surface, radius = 11f, center = Offset(sx, sy))
            drawCircle(color = lineColor, radius = 7f, center = Offset(sx, sy))
        }
    }
}
