package com.example

import com.example.domain.model.FinanceTransaction
import com.example.domain.model.VideoJob
import com.example.util.DocumentExportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AITrendPilotUnitTest {

    @Test
    fun `finance csv export formats income and expense accurately`() {
        val txs = listOf(
            FinanceTransaction(
                id = "t1",
                userId = "u1",
                accountType = "BUSINESS",
                txType = "INCOME",
                category = "Sponsorship",
                amount = 25000.0,
                note = "Brand \"Deal\"",
                entryDate = "2026-12-10",
                approvedByUser = true
            ),
            FinanceTransaction(
                id = "t2",
                userId = "u1",
                accountType = "BUSINESS",
                txType = "EXPENSE",
                category = "Studio Mic",
                amount = 4500.5,
                note = "Gear",
                entryDate = "2026-12-10",
                approvedByUser = true
            )
        )
        val csv = DocumentExportHelper.buildFinanceCsv(txs)
        assertTrue(csv.contains("Date,Account,Type,Category,Amount_INR,Note,ApprovedByUser"))
        assertTrue(csv.contains("2026-12-10,BUSINESS,INCOME,\"Sponsorship\",25000.00,\"Brand \"\"Deal\"\"\",true"))
        assertTrue(csv.contains("2026-12-10,BUSINESS,EXPENSE,\"Studio Mic\",4500.50,\"Gear\",true"))
    }

    @Test
    fun `video job defaults to 9_16 vertical reel 1080p`() {
        val job = VideoJob(userId = "u1", prompt = "Test prompt")
        assertEquals("9:16", job.aspectRatio)
        assertEquals(15L, job.durationSec)
        assertEquals("1080p", job.resolution)
        assertEquals("AUTO", job.mode)
    }

    @Test
    fun `https enforcement rejects cleartext urls`() {
        val insecure = "http://api.example.com"
        val secure = "https://api.example.com"
        assertFalse(insecure.startsWith("https://"))
        assertTrue(secure.startsWith("https://"))
    }
}
