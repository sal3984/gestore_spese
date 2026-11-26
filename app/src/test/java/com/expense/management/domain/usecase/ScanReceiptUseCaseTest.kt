package com.expense.management.domain.usecase

import com.expense.management.domain.model.ReceiptScanOutcome
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Scansione dello scontrino")
class ScanReceiptUseCaseTest {

    private val scan = ScanReceiptUseCase()

    @Test
    fun `a failed recognition is told apart from an image without text`() {
        assertEquals(ReceiptScanOutcome.RECOGNITION_FAILED, scan(null).outcome)
        assertEquals(ReceiptScanOutcome.NO_TEXT, scan("").outcome)
        assertEquals(ReceiptScanOutcome.NO_TEXT, scan("  \n ").outcome)
    }

    @Test
    fun `text without amount, merchant or date has nothing to apply`() {
        assertEquals(ReceiptScanOutcome.NO_DATA, scan("1234\n5678").outcome)
    }

    @Test
    fun `a receipt gives merchant, total and date`() {
        val result = scan(
            """
            Bar Centrale
            Via Roma 1
            Caffe 1,20
            TOTALE 12,50
            15/11/2026 10:32
            """.trimIndent(),
        )

        assertEquals(ReceiptScanOutcome.FOUND, result.outcome)
        assertEquals(listOf<Any?>("Bar Centrale", 12.5, "2026-11-15"), listOf(result.description, result.amount, result.date))
    }
}
