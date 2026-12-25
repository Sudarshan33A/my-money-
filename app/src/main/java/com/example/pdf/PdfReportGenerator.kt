package com.example.pdf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.example.data.DefaultCategories
import com.example.data.TransactionEntity
import com.example.data.TransactionStatus
import com.example.data.TransactionType
import com.example.data.TransactionUtils
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PdfReportResult(
    val file: File,
    val pageCount: Int,
    val transactionCount: Int
)

data class PdfRowBlock(
    val transaction: TransactionEntity,
    val txnIdLines: List<String>,
    val rrnLines: List<String>,
    val noteLines: List<String>,
    val estimatedHeight: Float
)

/**
 * Generates clean, multi-page A4 PDF transaction reports using Android's native PdfDocument API.
 * Uses StaticLayout wrapping (and pure-Kotlin wrapWithoutTruncation helper) for every column —
 * especially long Transaction IDs and UPI Reference Numbers (RRN) — so values are NEVER truncated.
 */
object PdfReportGenerator {

    private const val PAGE_WIDTH = 595 // A4 points (72 dpi)
    private const val PAGE_HEIGHT = 842
    private const val MARGIN = 36f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN * 2)
    private const val FOOTER_SPACE = 38f
    private const val MAX_MONO_CHARS_PER_LINE = 68

    private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.US)
    private val generatedFormat = SimpleDateFormat("dd MMM yyyy 'at' hh:mm a", Locale.US)

    /**
     * Wraps long identifiers across multiple lines without dropping or truncating any character.
     */
    fun wrapWithoutTruncation(text: String, maxCharsPerLine: Int = MAX_MONO_CHARS_PER_LINE): List<String> {
        if (text.length <= maxCharsPerLine) return listOf(text)
        val lines = mutableListOf<String>()
        var idx = 0
        while (idx < text.length) {
            val end = (idx + maxCharsPerLine).coerceAtMost(text.length)
            lines += text.substring(idx, end)
            idx = end
        }
        return lines
    }

    /**
     * Computes exact multi-page grouping using conservative row heights so nothing clips at page bottoms.
     */
    fun planPages(transactions: List<TransactionEntity>): List<List<PdfRowBlock>> {
        if (transactions.isEmpty()) return listOf(emptyList())
        val pages = mutableListOf<MutableList<PdfRowBlock>>()
        var currentPage = mutableListOf<PdfRowBlock>()
        var y = 164f // first page after banner + summary strip

        transactions.forEach { tx ->
            val txnLines = wrapWithoutTruncation("Transaction ID: ${tx.transactionId}")
            val rrnLines = wrapWithoutTruncation("UPI Reference (RRN): ${tx.upiReferenceNumber ?: "—"}")
            val noteLines = tx.note?.let { wrapWithoutTruncation("Note: $it", 88) }.orEmpty()
            val extraCount = listOfNotNull(tx.recipientUpiId, tx.recipientPhone, tx.merchantName).size
            val rowHeight = 36f +
                (txnLines.size * 11f) +
                (rrnLines.size * 11f) +
                (if (extraCount > 0) 14f else 0f) +
                (noteLines.size * 11f) +
                24f

            if (y + rowHeight > PAGE_HEIGHT - FOOTER_SPACE && currentPage.isNotEmpty()) {
                pages += currentPage
                currentPage = mutableListOf()
                y = 52f // continuation header height
            }
            currentPage += PdfRowBlock(tx, txnLines, rrnLines, noteLines, rowHeight)
            y += rowHeight + 8f
        }
        if (currentPage.isNotEmpty()) {
            pages += currentPage
        }
        return pages
    }

    fun generateReport(
        context: Context,
        transactions: List<TransactionEntity>,
        reportTitle: String = "My Money — Payment Ledger Report",
        filterDescription: String = "All Transactions"
    ): PdfReportResult {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val fileName = "my_money_report_${System.currentTimeMillis()}.pdf"
        val outputFile = File(reportsDir, fileName)

        val pdf = PdfDocument()
        val pageCount = renderIntoDocument(pdf, transactions, reportTitle, filterDescription)

        FileOutputStream(outputFile).use { stream ->
            pdf.writeTo(stream)
        }
        pdf.close()

        return PdfReportResult(
            file = outputFile,
            pageCount = pageCount,
            transactionCount = transactions.size
        )
    }

    internal fun renderIntoDocument(
        pdf: PdfDocument,
        transactions: List<TransactionEntity>,
        reportTitle: String,
        filterDescription: String
    ): Int {
        val accentPaint = Paint().apply {
            color = Color.rgb(13, 81, 60) // Deep forest emerald
            style = Paint.Style.FILL
        }
        val cardBgPaint = Paint().apply {
            color = Color.rgb(245, 247, 245)
            style = Paint.Style.FILL
        }
        val zebraPaint = Paint().apply {
            color = Color.rgb(250, 251, 250)
            style = Paint.Style.FILL
        }
        val dividerPaint = Paint().apply {
            color = Color.rgb(218, 224, 220)
            strokeWidth = 0.8f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(210, 232, 222)
            textSize = 9.5f
        }
        val summaryLabelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(88, 102, 95)
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val summaryValuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 30, 26)
            textSize = 13f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(24, 34, 30)
            textSize = 8.5f
        }
        val bodyBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(16, 26, 22)
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val monoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(36, 52, 46)
            textSize = 7.8f
            typeface = Typeface.MONOSPACE
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(92, 104, 98)
            textSize = 7.8f
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(112, 122, 117)
            textSize = 7.5f
        }

        val totalDebit = transactions
            .filter { it.typeEnum == TransactionType.DEBIT && it.statusEnum != TransactionStatus.FAILED }
            .sumOf { it.amountPaise }
        val totalCredit = transactions
            .filter { it.typeEnum == TransactionType.CREDIT && it.statusEnum != TransactionStatus.FAILED }
            .sumOf { it.amountPaise }
        val needsReviewCount = transactions.count { it.statusEnum == TransactionStatus.NEEDS_REVIEW }
        val missingTxnCount = transactions.count { it.hasMissingTransactionId }
        val missingRecipientCount = transactions.count { it.hasMissingRecipient }

        var pageNumber = 1
        var page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
        var canvas = page.canvas
        var y = 0f

        fun drawFooter(c: Canvas, num: Int) {
            c.drawLine(MARGIN, PAGE_HEIGHT - 28f, PAGE_WIDTH - MARGIN, PAGE_HEIGHT - 28f, dividerPaint)
            c.drawText("My Money • Generated ${generatedFormat.format(Date())}", MARGIN, PAGE_HEIGHT - 15f, footerPaint)
            val pageText = "Page $num"
            val w = footerPaint.measureText(pageText)
            c.drawText(pageText, PAGE_WIDTH - MARGIN - w, PAGE_HEIGHT - 15f, footerPaint)
        }

        fun startNewPage(): Float {
            drawFooter(canvas, pageNumber)
            pdf.finishPage(page)
            pageNumber++
            page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create())
            canvas = page.canvas
            // Compact continuation header
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 36f, accentPaint)
            canvas.drawText("$reportTitle (Continued)", MARGIN, 23f, subtitlePaint.apply { textSize = 10f; color = Color.WHITE })
            return 52f
        }

        // First page banner header
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 76f, accentPaint)
        canvas.drawText(reportTitle, MARGIN, 36f, titlePaint)
        canvas.drawText(
            "Filter: $filterDescription  •  ${transactions.size} transactions  •  Generated ${generatedFormat.format(Date())}",
            MARGIN,
            56f,
            subtitlePaint
        )
        y = 92f

        // Summary strip
        val stripHeight = 56f
        canvas.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + stripHeight, 8f, 8f, cardBgPaint)
        val colWidth = CONTENT_WIDTH / 4f
        val stats = listOf(
            "TOTAL DEBIT" to TransactionUtils.formatPaise(totalDebit),
            "TOTAL CREDIT" to TransactionUtils.formatPaise(totalCredit),
            "NEEDS REVIEW" to "$needsReviewCount entries",
            "MISSING DATA" to "$missingRecipientCount rec. / $missingTxnCount ID"
        )
        stats.forEachIndexed { idx, (label, value) ->
            val sx = MARGIN + idx * colWidth + 12f
            canvas.drawText(label, sx, y + 20f, summaryLabelPaint)
            canvas.drawText(value, sx, y + 40f, summaryValuePaint.apply {
                textSize = if (idx == 3) 10.2f else 12.5f
            })
        }
        y += stripHeight + 16f

        if (transactions.isEmpty()) {
            canvas.drawText("No transactions match this report filter.", MARGIN, y + 20f, bodyPaint)
            drawFooter(canvas, pageNumber)
            pdf.finishPage(page)
            return pageNumber
        }

        // Render each transaction as a full, non-truncated card row
        // Guarantees arbitrarily long Transaction IDs and RRNs wrap across lines completely.
        transactions.forEachIndexed { index, tx ->
            val catName = DefaultCategories.byId(tx.categoryId).name
            val dateStr = dateTimeFormat.format(Date(tx.transactionDateTime))
            val amountStr = buildString {
                if (tx.typeEnum == TransactionType.DEBIT) append("-")
                else if (tx.typeEnum == TransactionType.CREDIT) append("+")
                append(TransactionUtils.formatPaise(tx.amountPaise))
            }

            val innerWidth = (CONTENT_WIDTH - 20f).toInt()
            val headerLeft = "${index + 1}. ${tx.recipientName}"
            val metaLine = "$dateStr  •  $catName  •  ${tx.paymentMethod}  •  ${tx.typeEnum.label}  •  ${tx.statusEnum.label}  •  ${tx.sourceEnum.label}"
            val txnIdLine = "Transaction ID: ${tx.transactionId}"
            val rrnLine = "UPI Reference (RRN): ${tx.upiReferenceNumber ?: "—"}"

            val extraParts = buildList {
                tx.recipientUpiId?.let { add("UPI ID: $it") }
                tx.recipientPhone?.let { add("Phone: $it") }
                tx.merchantName?.takeIf { !it.equals(tx.recipientName, ignoreCase = true) }?.let { add("Merchant: $it") }
            }
            val extraLine = extraParts.joinToString("   |   ")
            val noteLine = tx.note?.let { "Note: $it" }.orEmpty()

            // Build StaticLayouts to measure exact height with zero truncation
            val nameLayout = buildLayout(headerLeft, bodyBoldPaint, (CONTENT_WIDTH - 130f).toInt())
            val metaLayout = buildLayout(metaLine, mutedPaint, innerWidth)
            val txnIdLayout = buildLayout(txnIdLine, monoPaint, innerWidth)
            val rrnLayout = buildLayout(rrnLine, monoPaint, innerWidth)
            val extraLayout = if (extraLine.isNotEmpty()) buildLayout(extraLine, mutedPaint, innerWidth) else null
            val noteLayout = if (noteLine.isNotEmpty()) buildLayout(noteLine, bodyPaint, innerWidth) else null

            val rowHeight = 10f +
                nameLayout.height + 3f +
                metaLayout.height + 4f +
                txnIdLayout.height + 2f +
                rrnLayout.height +
                (if (extraLayout != null) 3f + extraLayout.height else 0f) +
                (if (noteLayout != null) 3f + noteLayout.height else 0f) +
                10f

            if (y + rowHeight > PAGE_HEIGHT - FOOTER_SPACE) {
                y = startNewPage()
            }

            if (index % 2 == 0) {
                canvas.drawRoundRect(MARGIN, y, PAGE_WIDTH - MARGIN, y + rowHeight, 5f, 5f, zebraPaint)
            }
            canvas.drawRoundRect(
                MARGIN,
                y,
                PAGE_WIDTH - MARGIN,
                y + rowHeight,
                5f,
                5f,
                Paint().apply {
                    color = Color.rgb(220, 226, 222)
                    style = Paint.Style.STROKE
                    strokeWidth = 0.7f
                }
            )

            var cy = y + 8f
            val x = MARGIN + 10f

            // Recipient name (wrapped) + Amount right-aligned
            drawLayout(canvas, nameLayout, x, cy)
            val amountPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 10f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                color = when {
                    tx.statusEnum == TransactionStatus.FAILED -> Color.rgb(180, 45, 45)
                    tx.statusEnum == TransactionStatus.PENDING -> Color.rgb(168, 104, 14)
                    tx.statusEnum == TransactionStatus.NEEDS_REVIEW -> Color.rgb(156, 76, 20)
                    tx.typeEnum == TransactionType.CREDIT -> Color.rgb(13, 118, 76)
                    else -> Color.rgb(20, 32, 28)
                }
            }
            val amountWidth = amountPaint.measureText(amountStr)
            canvas.drawText(amountStr, PAGE_WIDTH - MARGIN - 10f - amountWidth, cy + 10f, amountPaint)
            cy += nameLayout.height + 3f

            drawLayout(canvas, metaLayout, x, cy)
            cy += metaLayout.height + 4f

            // Full wrapped Transaction ID — NEVER truncated!
            drawLayout(canvas, txnIdLayout, x, cy)
            cy += txnIdLayout.height + 2f

            // Full wrapped UPI Reference Number (RRN)
            drawLayout(canvas, rrnLayout, x, cy)
            cy += rrnLayout.height

            if (extraLayout != null) {
                cy += 3f
                drawLayout(canvas, extraLayout, x, cy)
                cy += extraLayout.height
            }
            if (noteLayout != null) {
                cy += 3f
                drawLayout(canvas, noteLayout, x, cy)
            }

            y += rowHeight + 8f
        }

        drawFooter(canvas, pageNumber)
        pdf.finishPage(page)
        return pageNumber
    }

    private fun buildLayout(text: String, paint: TextPaint, widthPx: Int): StaticLayout {
        val safeWidth = widthPx.coerceAtLeast(40)
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, safeWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(1.2f, 1.0f)
            .setIncludePad(false)
            .build()
    }

    private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }
}
