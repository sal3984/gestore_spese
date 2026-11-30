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
import com.expense.management.domain.model.AmexInstallmentStrategy
import com.expense.management.domain.model.CardExposure
import com.expense.management.domain.model.CardStatement
import com.expense.management.domain.model.CycleStatus
import com.expense.management.domain.model.StatementCycle
import com.expense.management.domain.model.StatementEntry
import com.expense.management.domain.model.StatementInstallment
import com.expense.management.domain.model.StatementPagoFlexPlan
import com.expense.management.ui.format.formatMoney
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
    fun anAmexStatementMarksPagoFlexPurchasesAndListsInstallmentsAndPlans() {
        compose.setContent {
            CardStatementScreen(
                statement = amexStatement(),
                currencySymbol = "€",
                locale = Locale.ITALY,
                isAmountHidden = false,
                onAlignSettlement = {},
                onNavigateBack = {},
            )
        }

        compose.onNodeWithText(context.getString(R.string.pagoflex_title)).assertIsDisplayed()
        val installment = context.getString(R.string.card_statement_installment, 1, 6, "Televisore")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(installment))
        compose.onNodeWithText(installment).assertIsDisplayed()
        val remaining = context.getString(R.string.card_statement_plan_remaining, "€ 500,00", "10/08")
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(remaining))
        compose.onNodeWithText(remaining).assertIsDisplayed()
    }

    @Test
    fun aPlanWhosePurchaseIsGoneGetsTheGenericNameNotABrand() {
        val statement = amexStatement().let { s ->
            s.copy(
                // Senza l'etichetta sull'acquisto: il nome generico puo' venire solo da rata e piano
                upcomingCharges = s.upcomingCharges.map { c ->
                    c.copy(installments = c.installments.map { it.copy(description = "") }, entries = c.entries.map { it.copy(pagoFlex = false) })
                },
                pagoFlexPlans = s.pagoFlexPlans.map { it.copy(description = "") },
            )
        }
        compose.setContent {
            CardStatementScreen(
                statement = statement,
                currencySymbol = "€",
                locale = Locale.ITALY,
                isAmountHidden = false,
                onAlignSettlement = {},
                onNavigateBack = {},
            )
        }

        val generic = context.getString(R.string.pagoflex_title)
        assertEquals("Piano rateale", generic)
        val installment = context.getString(R.string.card_statement_installment, 1, 6, generic)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(installment))
        compose.onNodeWithText(installment).assertIsDisplayed()
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(context.getString(R.string.card_statement_pagoflex_plans)))
        // Titolo della card del piano, sotto la sezione dei piani
        compose.onNodeWithText(generic).assertIsDisplayed()
    }

    @Test
    fun editingAPlanStartsFromTheRemainingInstallmentsWithAFormattedAmount() {
        compose.setContent {
            CardStatementScreen(
                statement = amexStatement(),
                currencySymbol = "€",
                locale = Locale.ITALY,
                isAmountHidden = false,
                onAlignSettlement = {},
                onNavigateBack = {},
            )
        }

        val edit = context.getString(R.string.edit)
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(edit))
        compose.onNodeWithText(edit).performClick()

        // 500 restanti su 5 rate: 100 al mese, con i decimali della lingua e non "100.0"
        val perMonth = formatMoney(100.0, "€", Locale.getDefault())
        compose.onNodeWithText(context.getString(R.string.amex_installment_per_month, perMonth)).assertIsDisplayed()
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

    private fun amexStatement() = statement().copy(
        cardId = "amex1",
        upcomingCharges = listOf(
            cycle("amex1:2026-11", YearMonth.of(2026, 11), CycleStatus.CLOSED, total = 400.0, settled = null).copy(
                entries = listOf(
                    StatementEntry("tv", "Televisore", LocalDate.of(2026, 11, 12), 600.0, isCredit = false, pagoFlex = true),
                    StatementEntry("spesa", "Spesa", LocalDate.of(2026, 11, 5), 300.0, isCredit = false),
                ),
                installments = listOf(StatementInstallment("pf1", "Televisore", 1, 6, LocalDate.of(2026, 12, 10), 100.0)),
            ),
        ),
        openCycles = emptyList(),
        history = emptyList(),
        pagoFlexPlans = listOf(
            StatementPagoFlexPlan(
                planId = "pf1", description = "Televisore", totalAmount = 600.0, installmentCount = 6, paidCount = 1,
                installmentAmount = 100.0, remaining = 500.0, nextDueDate = LocalDate.of(2026, 8, 10),
                strategy = AmexInstallmentStrategy.FixedDuration(6), cycleDueDate = "2026-12-10",
            ),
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
