package com.waterok.app

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportPdf {

    private const val PAGE_W = 595      // A4 width  in points (72 dpi)
    private const val PAGE_H = 842      // A4 height in points
    private const val MARGIN = 48
    private const val LINE_BOTTOM_LIMIT = PAGE_H - MARGIN

    private val dayFmt = SimpleDateFormat("EEEE, d MMM yyyy", Locale.getDefault())
    private val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

    fun build(ctx: Context, entries: List<DrinkEntry>): Uri {
        val doc = PdfDocument()
        val cursor = PageCursor(doc)

        val titlePaint = paint(0xFF02101D.toInt(), 22f, bold = true)
        val mutedPaint = paint(0xFF6B7B86.toInt(), 11f)
        val textPaint = paint(0xFF0B1B2B.toInt(), 12f)
        val labelPaint = paint(0xFF6B7B86.toInt(), 11f)
        val accentPaint = paint(0xFF1FA8C9.toInt(), 16f, bold = true)
        val headPaint = paint(0xFF0E3354.toInt(), 14f, bold = true)
        val rulePaint = Paint().apply { color = 0xFFDDE7ED.toInt(); strokeWidth = 1f }

        cursor.text("WaterOk hydration report", titlePaint, 28f)
        cursor.text(
            "Generated ${dayFmt.format(Date())} at ${timeFmt.format(Date())}",
            mutedPaint, 20f,
        )
        cursor.rule(rulePaint, 14f)

        if (entries.isEmpty()) {
            cursor.text("No hydration data yet.", textPaint)
        } else {
            val sorted = entries.sortedBy { it.timestamp }
            val drank = sorted.filter { !it.skipped }
            val skipped = sorted.filter { it.skipped }
            val byDay = sorted.groupBy { dayFmt.format(Date(it.timestamp)) }
            val gaps = drank.zipWithNext { a, b -> b.timestamp - a.timestamp }
            val avgGapMin = if (gaps.isNotEmpty()) gaps.average() / 60_000 else 0.0
            val longestGapMin = (gaps.maxOrNull() ?: 0L) / 60_000

            cursor.text("Summary", headPaint, 22f)
            cursor.statRow("Entries logged",  sorted.size.toString(),       labelPaint, accentPaint)
            cursor.statRow("Drinks completed", drank.size.toString(),       labelPaint, accentPaint)
            cursor.statRow("Skipped",          skipped.size.toString(),     labelPaint, accentPaint)
            cursor.statRow("Days tracked",     byDay.size.toString(),       labelPaint, accentPaint)
            cursor.statRow(
                "Avg drinks / day",
                "%.1f".format(drank.size.toDouble() / byDay.size.coerceAtLeast(1)),
                labelPaint, accentPaint,
            )
            if (drank.size >= 2) {
                cursor.statRow(
                    "Avg gap between drinks",
                    "%.1f min".format(avgGapMin),
                    labelPaint, accentPaint,
                )
                cursor.statRow(
                    "Longest gap",
                    "$longestGapMin min",
                    labelPaint, accentPaint,
                )
            }
            cursor.advance(8f)
            cursor.rule(rulePaint, 14f)

            cursor.text("By day", headPaint, 22f)
            for ((day, dayEntries) in byDay) {
                val d = dayEntries.count { !it.skipped }
                val s = dayEntries.size - d
                cursor.text(day, headPaint, 18f)
                cursor.text("$d drinks · $s skipped", mutedPaint, 16f)
                for (e in dayEntries) {
                    val mark = if (e.skipped) "skipped" else "drank"
                    cursor.text(
                        "    ${timeFmt.format(Date(e.timestamp))}    $mark",
                        textPaint, 15f,
                    )
                }
                cursor.advance(6f)
            }
        }

        cursor.finish()

        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        val out = File(dir, "waterok-report-${System.currentTimeMillis()}.pdf")
        FileOutputStream(out).use { doc.writeTo(it) }
        doc.close()

        return FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", out)
    }

    private fun paint(argb: Int, size: Float, bold: Boolean = false): Paint =
        Paint().apply {
            color = argb
            textSize = size
            isAntiAlias = true
            isFakeBoldText = bold
        }

    private class PageCursor(private val doc: PdfDocument) {
        private var pageNum = 1
        private var page = doc.startPage(
            PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create()
        )
        private var y = MARGIN.toFloat()

        fun text(line: String, p: Paint, lineHeight: Float = 16f) {
            if (y + lineHeight > LINE_BOTTOM_LIMIT) newPage()
            page.canvas.drawText(line, MARGIN.toFloat(), y, p)
            y += lineHeight
        }

        fun statRow(label: String, value: String, lp: Paint, vp: Paint, lineHeight: Float = 18f) {
            if (y + lineHeight > LINE_BOTTOM_LIMIT) newPage()
            val canvas = page.canvas
            canvas.drawText(label, MARGIN.toFloat(), y, lp)
            val w = vp.measureText(value)
            canvas.drawText(value, (PAGE_W - MARGIN) - w, y, vp)
            y += lineHeight
        }

        fun rule(p: Paint, spacing: Float = 12f) {
            if (y + spacing > LINE_BOTTOM_LIMIT) newPage()
            page.canvas.drawLine(MARGIN.toFloat(), y, (PAGE_W - MARGIN).toFloat(), y, p)
            y += spacing
        }

        fun advance(dy: Float) {
            y += dy
            if (y > LINE_BOTTOM_LIMIT) newPage()
        }

        fun finish() {
            doc.finishPage(page)
        }

        private fun newPage() {
            doc.finishPage(page)
            pageNum++
            page = doc.startPage(
                PdfDocument.PageInfo.Builder(PAGE_W, PAGE_H, pageNum).create()
            )
            y = MARGIN.toFloat()
        }
    }
}
