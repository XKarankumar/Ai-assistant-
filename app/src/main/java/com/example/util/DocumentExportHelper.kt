package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import com.example.domain.model.FinanceTransaction
import java.io.OutputStreamWriter
import java.util.Locale

object DocumentExportHelper {

    fun buildFinanceCsv(transactions: List<FinanceTransaction>): String {
        val sb = StringBuilder()
        sb.appendLine("Date,Account,Type,Category,Amount_INR,Note,ApprovedByUser")
        for (tx in transactions) {
            val safeCat = tx.category.replace("\"", "\"\"")
            val safeNote = tx.note.replace("\"", "\"\"")
            sb.appendLine(
                "${tx.entryDate},${tx.accountType},${tx.txType},\"$safeCat\",${String.format(Locale.US, "%.2f", tx.amount)},\"$safeNote\",${tx.approvedByUser}"
            )
        }
        return sb.toString()
    }

    fun writeTextToUri(context: Context, uri: Uri, content: String): Result<Unit> = runCatching {
        context.contentResolver.openOutputStream(uri)?.use { stream ->
            OutputStreamWriter(stream, Charsets.UTF_8).use { writer ->
                writer.write(content)
            }
        } ?: error("Unable to open output stream for selected file.")
    }

    fun writeFinancePdfToUri(
        context: Context,
        uri: Uri,
        accountLabel: String,
        transactions: List<FinanceTransaction>
    ): Result<Unit> = runCatching {
        val income = transactions.filter { it.txType == "INCOME" }.sumOf { it.amount }
        val expense = transactions.filter { it.txType == "EXPENSE" }.sumOf { it.amount }
        val netProfit = income - expense

        val document = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create()
        var page = document.startPage(pageInfo)
        var canvas = page.canvas

        val titlePaint = Paint().apply {
            color = Color.rgb(235, 0, 40)
            textSize = 20f
            isFakeBoldText = true
        }
        val headerPaint = Paint().apply {
            color = Color.BLACK
            textSize = 13f
            isFakeBoldText = true
        }
        val bodyPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 11f
        }

        var y = 50f
        canvas.drawText("AITrendPilot Financial Ledger Report", 40f, y, titlePaint)
        y += 24f
        canvas.drawText("Account Scope: $accountLabel", 40f, y, headerPaint)
        y += 20f
        canvas.drawText(
            String.format(
                Locale.US,
                "Total Income: INR %.2f   |   Total Expense: INR %.2f   |   Net P&L: INR %.2f",
                income,
                expense,
                netProfit
            ),
            40f,
            y,
            headerPaint
        )
        y += 28f
        canvas.drawText("Date        | Account   | Type     | Category           | Amount (INR)", 40f, y, headerPaint)
        y += 16f

        for (tx in transactions) {
            if (y > 790f) {
                document.finishPage(page)
                page = document.startPage(pageInfo)
                canvas = page.canvas
                y = 50f
            }
            val line = String.format(
                Locale.US,
                "%-11s | %-9s | %-8s | %-18s | %.2f",
                tx.entryDate.take(11),
                tx.accountType.take(9),
                tx.txType.take(8),
                tx.category.take(18),
                tx.amount
            )
            canvas.drawText(line, 40f, y, bodyPaint)
            y += 16f
        }
        document.finishPage(page)

        context.contentResolver.openOutputStream(uri)?.use { out ->
            document.writeTo(out)
        } ?: error("Unable to open PDF output stream.")
        document.close()
    }
}
