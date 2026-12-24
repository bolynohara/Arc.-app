package com.example.core.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.core.utils.Formatters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfExportHelper {
    private const val PAGE_WIDTH = 595 // A4 width in pt (72 dpi)
    private const val PAGE_HEIGHT = 842 // A4 height in pt (72 dpi)
    private const val MARGIN_H = 36f
    private const val MARGIN_TOP = 38f
    private const val MARGIN_BOTTOM = 44f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_H * 2f)

    private val PRIMARY_COLOR = Color.rgb(10, 126, 120) // Teal accent
    private val TEXT_DARK = Color.rgb(15, 23, 42)
    private val TEXT_MUTED = Color.rgb(100, 116, 139)
    private val BORDER_LIGHT = Color.rgb(226, 232, 240)
    private val BG_SOFT = Color.rgb(241, 245, 249)
    private val INCOME_GREEN = Color.rgb(5, 150, 105)
    private val EXPENSE_RED = Color.rgb(225, 29, 72)

    suspend fun exportFinanceReportPdf(
        context: Context,
        uri: Uri,
        records: List<FinanceRecord>
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val sorted = records.sortedByDescending { it.dateMillis }
            val totalIncome = sorted.filter { it.isIncome }.sumOf { it.amount }
            val totalExpense = sorted.filter { !it.isIncome }.sumOf { it.amount }
            val balance = totalIncome - totalExpense
            val dateFmt = SimpleDateFormat("dd/MM/yy", Locale.US)
            val stampFmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"))

            val doc = PdfDocument()
            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            var canvas = page.canvas
            var y = MARGIN_TOP

            fun finishPageWithFooter() {
                drawFooter(canvas, pageNum, "Arc. • Laporan Keuangan")
                doc.finishPage(page)
            }

            fun newPage() {
                finishPageWithFooter()
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN_TOP
            }

            fun ensureSpace(needed: Float, redrawTableHeader: Boolean = false) {
                if (y + needed > PAGE_HEIGHT - MARGIN_BOTTOM) {
                    newPage()
                    if (redrawTableHeader) {
                        y = drawFinanceTableHeader(canvas, y)
                    }
                }
            }

            // Title Header
            y = drawDocumentHeader(
                canvas = canvas,
                startY = y,
                title = "Laporan Keuangan",
                subtitle = "Diekspor pada ${stampFmt.format(Date())} • ${sorted.size} transaksi"
            )

            // Summary cards (3 columns)
            val cardGap = 10f
            val cardW = (CONTENT_WIDTH - cardGap * 2f) / 3f
            val cardH = 54f
            drawSummaryBox(
                canvas = canvas,
                x = MARGIN_H,
                y = y,
                w = cardW,
                h = cardH,
                label = "TOTAL PEMASUKAN",
                value = Formatters.rupiah(totalIncome),
                valueColor = INCOME_GREEN
            )
            drawSummaryBox(
                canvas = canvas,
                x = MARGIN_H + cardW + cardGap,
                y = y,
                w = cardW,
                h = cardH,
                label = "TOTAL PENGELUARAN",
                value = Formatters.rupiah(totalExpense),
                valueColor = EXPENSE_RED
            )
            drawSummaryBox(
                canvas = canvas,
                x = MARGIN_H + (cardW + cardGap) * 2f,
                y = y,
                w = cardW,
                h = cardH,
                label = "SALDO BERSIH",
                value = Formatters.rupiah(balance),
                valueColor = if (balance >= 0L) PRIMARY_COLOR else EXPENSE_RED
            )
            y += cardH + 20f

            // Table Header
            y = drawFinanceTableHeader(canvas, y)

            val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TEXT_DARK
                textSize = 9.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            }
            val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TEXT_MUTED
                textSize = 8f
            }
            val amtPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 9.2f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.RIGHT
            }
            val rowLinePaint = Paint().apply {
                color = BORDER_LIGHT
                strokeWidth = 0.8f
            }

            if (sorted.isEmpty()) {
                val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = TEXT_MUTED
                    textSize = 10f
                }
                canvas.drawText("Belum ada data transaksi keuangan.", MARGIN_H + 8f, y + 18f, emptyPaint)
            } else {
                sorted.forEachIndexed { idx, item ->
                    val noteLines = if (item.note.isNotBlank()) wrapText(item.note, subPaint, 195f) else emptyList()
                    val titleLines = wrapText(item.title.ifBlank { "Transaksi" }, cellPaint, 195f)
                    val rowH = maxOf(
                        24f,
                        8f + (titleLines.size * 12f) + (noteLines.size * 10.5f) + 6f
                    )
                    ensureSpace(rowH, redrawTableHeader = true)

                    if (idx % 2 == 1) {
                        val bg = Paint().apply { color = Color.rgb(248, 250, 252) }
                        canvas.drawRect(MARGIN_H, y, MARGIN_H + CONTENT_WIDTH, y + rowH, bg)
                    }

                    // Date
                    canvas.drawText(dateFmt.format(Date(item.dateMillis)), MARGIN_H + 6f, y + 15f, cellPaint)

                    // Title + Note
                    var ty = y + 14f
                    titleLines.forEach { line ->
                        canvas.drawText(line, MARGIN_H + 66f, ty, cellPaint)
                        ty += 12f
                    }
                    noteLines.forEach { line ->
                        canvas.drawText(line, MARGIN_H + 66f, ty - 1f, subPaint)
                        ty += 10.5f
                    }

                    // Category
                    val catText = truncateText(item.category.ifBlank { "Lainnya" }, cellPaint, 88f)
                    canvas.drawText(catText, MARGIN_H + 272f, y + 15f, cellPaint)

                    // Type
                    val typeLabel = if (item.isIncome) "Masuk" else "Keluar"
                    val typePaint = Paint(cellPaint).apply {
                        color = if (item.isIncome) INCOME_GREEN else EXPENSE_RED
                        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    canvas.drawText(typeLabel, MARGIN_H + 368f, y + 15f, typePaint)

                    // Amount (right-aligned)
                    amtPaint.color = if (item.isIncome) INCOME_GREEN else EXPENSE_RED
                    val sign = if (item.isIncome) "+" else "-"
                    canvas.drawText(
                        "$sign${Formatters.rupiah(item.amount)}",
                        MARGIN_H + CONTENT_WIDTH - 6f,
                        y + 15f,
                        amtPaint
                    )

                    y += rowH
                    canvas.drawLine(MARGIN_H, y, MARGIN_H + CONTENT_WIDTH, y, rowLinePaint)
                }
            }

            finishPageWithFooter()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                doc.writeTo(out)
            } ?: error("Gagal membuka file tujuan PDF.")
            doc.close()
            sorted.size
        }
    }

    suspend fun exportDailyNotesPdf(
        context: Context,
        uri: Uri,
        journals: List<JournalEntry>,
        notes: List<NoteItem>
    ): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val sortedJournals = journals.sortedByDescending { it.dateMillis }
            val sortedNotes = notes.sortedWith(compareByDescending<NoteItem> { it.isPinned }.thenByDescending { it.updatedAt })
            val totalCount = sortedJournals.size + sortedNotes.size
            val dateFmt = SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.forLanguageTag("id-ID"))
            val dayFmt = SimpleDateFormat("EEEE, dd MMM yyyy", Locale.forLanguageTag("id-ID"))

            val doc = PdfDocument()
            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            var canvas = page.canvas
            var y = MARGIN_TOP

            fun finishPageWithFooter() {
                drawFooter(canvas, pageNum, "Arc. • Catatan & Jurnal Harian")
                doc.finishPage(page)
            }

            fun newPage() {
                finishPageWithFooter()
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = MARGIN_TOP
            }

            fun ensureSpace(needed: Float) {
                if (y + needed > PAGE_HEIGHT - MARGIN_BOTTOM) {
                    newPage()
                }
            }

            y = drawDocumentHeader(
                canvas = canvas,
                startY = y,
                title = "Catatan & Jurnal Harian",
                subtitle = "Diekspor pada ${dateFmt.format(Date())} • ${sortedJournals.size} jurnal • ${sortedNotes.size} catatan"
            )

            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = PRIMARY_COLOR
                textSize = 12f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TEXT_DARK
                textSize = 11f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TEXT_MUTED
                textSize = 8.5f
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = TEXT_DARK
                textSize = 9.5f
            }
            val boxBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = BG_SOFT
            }
            val boxBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = BORDER_LIGHT
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
            }

            // Section 1: Jurnal Harian
            if (sortedJournals.isNotEmpty()) {
                ensureSpace(30f)
                canvas.drawText("JURNAL HARIAN (${sortedJournals.size})", MARGIN_H, y + 10f, sectionPaint)
                y += 18f

                sortedJournals.forEach { entry ->
                    val contentLines = wrapText(entry.content.ifBlank { "-" }, bodyPaint, CONTENT_WIDTH - 24f)
                    val gratitudeLines = if (entry.gratitude.isNotBlank()) {
                        wrapText("Syukur: ${entry.gratitude}", metaPaint, CONTENT_WIDTH - 24f)
                    } else emptyList()
                    val titleLines = wrapText(entry.title.ifBlank { "Jurnal Harian" }, titlePaint, CONTENT_WIDTH - 24f)

                    val cardH = 12f + (titleLines.size * 14f) + 12f + (contentLines.size * 13f) +
                        (if (gratitudeLines.isNotEmpty()) 6f + gratitudeLines.size * 11.5f else 0f) + 12f

                    // If card is taller than a single remaining page, start a new page first
                    ensureSpace(minOf(cardH, PAGE_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM - 20f))

                    val rect = RectF(MARGIN_H, y, MARGIN_H + CONTENT_WIDTH, y + minOf(cardH, PAGE_HEIGHT - MARGIN_BOTTOM - y))
                    canvas.drawRoundRect(rect, 8f, 8f, boxBgPaint)
                    canvas.drawRoundRect(rect, 8f, 8f, boxBorderPaint)

                    var cy = y + 18f
                    titleLines.forEach { line ->
                        canvas.drawText(line, MARGIN_H + 12f, cy, titlePaint)
                        cy += 14f
                    }
                    canvas.drawText(
                        "${dayFmt.format(Date(entry.dateMillis))} • Mood: ${entry.mood}",
                        MARGIN_H + 12f,
                        cy - 2f,
                        metaPaint
                    )
                    cy += 13f

                    contentLines.forEach { line ->
                        if (cy > PAGE_HEIGHT - MARGIN_BOTTOM - 10f) {
                            newPage()
                            cy = y + 12f
                        }
                        canvas.drawText(line, MARGIN_H + 12f, cy, bodyPaint)
                        cy += 13f
                    }
                    if (gratitudeLines.isNotEmpty()) {
                        cy += 4f
                        gratitudeLines.forEach { line ->
                            if (cy > PAGE_HEIGHT - MARGIN_BOTTOM - 10f) {
                                newPage()
                                cy = y + 12f
                            }
                            canvas.drawText(line, MARGIN_H + 12f, cy, metaPaint)
                            cy += 11.5f
                        }
                    }
                    y = maxOf(rect.bottom, cy) + 10f
                }
                y += 8f
            }

            // Section 2: Catatan
            if (sortedNotes.isNotEmpty()) {
                ensureSpace(30f)
                canvas.drawText("CATATAN (${sortedNotes.size})", MARGIN_H, y + 10f, sectionPaint)
                y += 18f

                sortedNotes.forEach { note ->
                    val prefix = if (note.isPinned) "[Disematkan] " else ""
                    val titleLines = wrapText(prefix + note.title.ifBlank { "Catatan" }, titlePaint, CONTENT_WIDTH - 24f)
                    val contentLines = wrapText(note.content.ifBlank { "-" }, bodyPaint, CONTENT_WIDTH - 24f)
                    val cardH = 12f + (titleLines.size * 14f) + 12f + (contentLines.size * 13f) + 10f

                    ensureSpace(minOf(cardH, PAGE_HEIGHT - MARGIN_TOP - MARGIN_BOTTOM - 20f))

                    val rect = RectF(MARGIN_H, y, MARGIN_H + CONTENT_WIDTH, y + minOf(cardH, PAGE_HEIGHT - MARGIN_BOTTOM - y))
                    canvas.drawRoundRect(rect, 8f, 8f, boxBgPaint)
                    canvas.drawRoundRect(rect, 8f, 8f, boxBorderPaint)

                    var cy = y + 18f
                    titleLines.forEach { line ->
                        canvas.drawText(line, MARGIN_H + 12f, cy, titlePaint)
                        cy += 14f
                    }
                    canvas.drawText("Diperbarui: ${dateFmt.format(Date(note.updatedAt))}", MARGIN_H + 12f, cy - 2f, metaPaint)
                    cy += 13f

                    contentLines.forEach { line ->
                        if (cy > PAGE_HEIGHT - MARGIN_BOTTOM - 10f) {
                            newPage()
                            cy = y + 12f
                        }
                        canvas.drawText(line, MARGIN_H + 12f, cy, bodyPaint)
                        cy += 13f
                    }
                    y = maxOf(rect.bottom, cy) + 10f
                }
            }

            if (totalCount == 0) {
                canvas.drawText("Belum ada jurnal harian atau catatan untuk diekspor.", MARGIN_H, y + 20f, bodyPaint)
            }

            finishPageWithFooter()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                doc.writeTo(out)
            } ?: error("Gagal membuka file tujuan PDF.")
            doc.close()
            totalCount
        }
    }

    private fun drawDocumentHeader(
        canvas: Canvas,
        startY: Float,
        title: String,
        subtitle: String
    ): Float {
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = PRIMARY_COLOR }
        canvas.drawRoundRect(
            RectF(MARGIN_H, startY, MARGIN_H + CONTENT_WIDTH, startY + 52f),
            10f, 10f, barPaint
        )
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 255, 255, 255)
            textSize = 9.5f
        }
        canvas.drawText(title, MARGIN_H + 16f, startY + 25f, titlePaint)
        canvas.drawText(subtitle, MARGIN_H + 16f, startY + 41f, subPaint)
        return startY + 66f
    }

    private fun drawSummaryBox(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        label: String,
        value: String,
        valueColor: Int
    ) {
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = BG_SOFT }
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER_LIGHT
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_MUTED
            textSize = 7.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = valueColor
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rect = RectF(x, y, x + w, y + h)
        canvas.drawRoundRect(rect, 8f, 8f, bg)
        canvas.drawRoundRect(rect, 8f, 8f, border)
        canvas.drawText(label, x + 10f, y + 18f, labelPaint)
        val fitted = truncateText(value, valPaint, w - 20f)
        canvas.drawText(fitted, x + 10f, y + 38f, valPaint)
    }

    private fun drawFinanceTableHeader(canvas: Canvas, y: Float): Float {
        val h = 24f
        val bg = Paint().apply { color = Color.rgb(226, 232, 240) }
        canvas.drawRect(MARGIN_H, y, MARGIN_H + CONTENT_WIDTH, y + h, bg)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_DARK
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val rightP = Paint(p).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("TANGGAL", MARGIN_H + 6f, y + 15f, p)
        canvas.drawText("KETERANGAN", MARGIN_H + 66f, y + 15f, p)
        canvas.drawText("KATEGORI", MARGIN_H + 272f, y + 15f, p)
        canvas.drawText("JENIS", MARGIN_H + 368f, y + 15f, p)
        canvas.drawText("NOMINAL", MARGIN_H + CONTENT_WIDTH - 6f, y + 15f, rightP)
        return y + h
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int, label: String) {
        val linePaint = Paint().apply {
            color = BORDER_LIGHT
            strokeWidth = 0.8f
        }
        val fy = PAGE_HEIGHT - 28f
        canvas.drawLine(MARGIN_H, fy, MARGIN_H + CONTENT_WIDTH, fy, linePaint)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_MUTED
            textSize = 8.5f
        }
        val rightPaint = Paint(textPaint).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText(label, MARGIN_H, fy + 14f, textPaint)
        canvas.drawText("Halaman $pageNum", MARGIN_H + CONTENT_WIDTH, fy + 14f, rightPaint)
    }

    internal fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        val result = ArrayList<String>()
        text.split('\n').forEach { paragraph ->
            if (paragraph.isBlank()) {
                result.add("")
                return@forEach
            }
            val words = paragraph.split(Regex("""\s+"""))
            val current = StringBuilder()
            words.forEach { word ->
                val candidate = if (current.isEmpty()) word else "$current $word"
                if (paint.measureText(candidate) <= maxWidth) {
                    current.clear()
                    current.append(candidate)
                } else {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                    if (paint.measureText(word) <= maxWidth) {
                        current.append(word)
                    } else {
                        var chunk = ""
                        word.forEach { ch ->
                            if (paint.measureText(chunk + ch) <= maxWidth) {
                                chunk += ch
                            } else {
                                if (chunk.isNotEmpty()) result.add(chunk)
                                chunk = ch.toString()
                            }
                        }
                        if (chunk.isNotEmpty()) current.append(chunk)
                    }
                }
            }
            if (current.isNotEmpty()) result.add(current.toString())
        }
        return result.ifEmpty { listOf("") }
    }

    private fun truncateText(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }
}
