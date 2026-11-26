package com.expense.management.ui.screens.card

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.R
import com.expense.management.domain.model.CardExposure
import com.expense.management.domain.model.CardStatement
import com.expense.management.domain.model.CycleStatus
import com.expense.management.domain.model.StatementCycle
import com.expense.management.domain.model.StatementEntry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

/** Estratto carta: ciclo in corso, storico con addebito da allineare, ritorno indietro. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "it")
class CardStatementScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun anOutdatedChargeShowsTheWarningAndAlignsTheRightCycle() {
        val aligned = mutableListOf<String>()
        show(onAlign = { aligned += it })

        val warning = context.getString(R.string.card_statement_mismatch, "€ 195,00", "€ 180,00")
        // Lo storico sta in fondo a una LazyColumn: fuori schermo non e' composto finche' non si scorre
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(warning))
        compose.onNodeWithText(warning).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.card_statement_align)).performClick()

        assertEquals(listOf("visa1:2026-10"), aligned)
    }

    @Test
    fun theOpenCycleListsItsPurchasesAndTotal() {
        show()

        compose.onNodeWithText(context.getString(R.string.card_statement_cycle_of, "novembre")).assertIsDisplayed()
        compose.onNodeWithText("Pranzo · 28/10").assertIsDisplayed()
        // Totale del ciclo e riga dell'acquisto
        assertEquals(2, compose.onAllNodesWithText("€ 45,00").fetchSemanticsNodes().size)
    }

    @Test
    fun theBackArrowLeavesTheStatement() {
        var back = 0
        show(onBack = { back++ })

        compose.onNodeWithContentDescription(context.getString(R.string.back)).performClick()

        assertEquals(1, back)
    }

    private fun show(onAlign: (String) -> Unit = {}, onBack: () -> Unit = {}) {
        compose.setContent {
            CardStatementScreen(
                statement = statement(),
                currencySymbol = "€",
                locale = Locale.ITALY,
                isAmountHidden = false,
                onAlignSettlement = onAlign,
                onNavigateBack = onBack,
            )
        }
    }

    private fun statement() = CardStatement(
        cardId = "visa1",
        cardName = "Visa",
        limit = 2000.0,
        closingDay = 20,
        paymentDay = 15,
        exposure = CardExposure(exposure = 60.0, available = 1940.0, utilization = 0.03f),
        linkedAccountName = "Conto",
        upcomingCharges = emptyList(),
        openCycles = listOf(
            cycle("visa1:2026-11", YearMonth.of(2026, 11), CycleStatus.OPEN, total = 45.0, settled = null)
                .copy(entries = listOf(StatementEntry("tx1", "Pranzo", LocalDate.of(2026, 10, 28), 45.0, isCredit = false))),
        ),
        history = listOf(
            cycle("visa1:2026-10", YearMonth.of(2026, 10), CycleStatus.PAID, total = 195.0, settled = 180.0),
        ),
    )

    private fun cycle(id: String, month: YearMonth, status: CycleStatus, total: Double, settled: Double?) = StatementCycle(
        cycleId = id,
        cycleMonth = month,
        closingDate = month.atDay(20),
        dueDate = month.plusMonths(1).atDay(15),
        status = status,
        total = total,
        entries = emptyList(),
        scheduledEntries = emptyList(),
        settledAmount = settled,
        settledBeforeUpdate = false,
    )
}
