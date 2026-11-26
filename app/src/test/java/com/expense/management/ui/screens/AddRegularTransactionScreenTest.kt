package com.expense.management.ui.screens

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.R
import com.expense.management.data.CategoryEntity
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Aggiunta di una spesa dalla schermata di inserimento: cio' che l'utente scrive arriva al salvataggio. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "it")
class AddRegularTransactionScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val saved = mutableListOf<TransactionEntity>()

    @Test
    fun anExpenseWithAmountAndDescriptionIsSaved() {
        show()

        compose.onNodeWithText(context.getString(R.string.amount_converted_label, "€")).performTextInput("12,50")
        compose.onNodeWithText(context.getString(R.string.description)).performTextInput("Pizza")
        compose.onNodeWithText(context.getString(R.string.save)).performClick()

        val tx = saved.single()
        assertEquals(listOf<Any?>(12.5, "Pizza", TransactionType.EXPENSE, "food", LocalDate.now().toString()), listOf(tx.amount, tx.description, tx.type, tx.categoryId, tx.date))
    }

    @Test
    fun withoutAmountNothingIsSaved() {
        show()

        compose.onNodeWithText(context.getString(R.string.description)).performTextInput("Pizza")
        compose.onNodeWithText(context.getString(R.string.save)).performClick()

        assertTrue(saved.isEmpty())
    }

    private fun show() {
        compose.setContent {
            AddRegularTransactionScreen(
                transactionToEdit = null,
                currencySymbol = "€",
                dateFormat = "dd/MM/yyyy",
                suggestions = emptyList(),
                availableCategories = listOf(CategoryEntity("food", "Cibo", "x", TransactionType.EXPENSE)),
                onSave = { saved += it },
                onDelete = { _, _ -> },
                onBack = {},
                onDescriptionChange = {},
            )
        }
    }
}
