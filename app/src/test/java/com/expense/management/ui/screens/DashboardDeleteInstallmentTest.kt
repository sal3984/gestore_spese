package com.expense.management.ui.screens

import android.content.Context
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.R
import com.expense.management.data.CategoryEntity
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.DeleteType
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/** Cancellazione di una rata dalla dashboard: swipe sulla riga, scelta nel dialogo, richiesta giusta. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "it")
class DashboardDeleteInstallmentTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val deleted = mutableListOf<Pair<String, DeleteType>>()

    @Test
    fun deletingThisAndTheFollowingInstallments() {
        swipeInstallment()

        compose.onNodeWithText(context.getString(R.string.delete_this_and_subsequent)).performClick()

        assertEquals(listOf("rata2" to DeleteType.THIS_AND_SUBSEQUENT), deleted)
    }

    @Test
    fun deletingOnlyThisInstallment() {
        swipeInstallment()

        compose.onNodeWithText(context.getString(R.string.delete_single_installment)).performClick()

        assertEquals(listOf("rata2" to DeleteType.SINGLE), deleted)
    }

    @Test
    fun cancellingDeletesNothing() {
        swipeInstallment()

        compose.onNodeWithText(context.getString(R.string.cancel).uppercase()).performClick()

        assertEquals(emptyList<Pair<String, DeleteType>>(), deleted)
    }

    private fun swipeInstallment() {
        val today = LocalDate.now().toString()
        val installment = TransactionEntity(
            id = "rata2",
            date = today,
            description = "Divano (rata 2/6)",
            amount = 100.0,
            categoryId = "food",
            type = TransactionType.EXPENSE,
            isCreditCard = false,
            effectiveDate = today,
            originalAmount = 100.0,
            originalCurrency = "EUR",
            installmentNumber = 2,
            totalInstallments = 6,
            groupId = "divano",
        )
        compose.setContent {
            DashboardScreen(
                transactions = listOf(installment),
                // La lista del mese arriva gia' filtrata dal ViewModel
                dashboardFilteredTransactions = listOf(installment),
                categories = listOf(CategoryEntity("food", "Cibo", "x", TransactionType.EXPENSE)),
                currencySymbol = "€",
                dateFormat = "dd/MM/yyyy",
                earliestMonth = YearMonth.now(),
                currentDashboardMonth = YearMonth.now(),
                onMonthChange = {},
                onDelete = { id, type -> deleted += id to type },
                onEdit = { _, _ -> },
                isAmountHidden = false,
            )
        }
        compose.onNode(hasScrollAction()).performScrollToNode(hasText(installment.description))
        compose.onNodeWithText(installment.description).performTouchInput { swipeLeft() }
        compose.waitForIdle()
    }
}
