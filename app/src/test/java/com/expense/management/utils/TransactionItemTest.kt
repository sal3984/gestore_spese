package com.expense.management.utils

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.data.CategoryEntity
import com.expense.management.data.PaymentMethodEntity
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.PaymentProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** Riga movimento della dashboard: compatta, senza la data gia' presente nell'intestazione del giorno. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "it")
// Metriche del testo reali: con la grafica finta di Robolectric l'ellissi non si misura
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TransactionItemTest {

    @get:Rule
    val compose = createComposeRule()

    private val longDescription = "Spesa settimanale al supermercato sotto casa con consegna a domicilio"

    private fun show(description: String = longDescription) {
        val transaction = TransactionEntity(
            date = "2026-11-08",
            description = description,
            amount = 84.37,
            categoryId = "food",
            type = TransactionType.EXPENSE,
            isCreditCard = false,
            effectiveDate = "2026-11-08",
            originalAmount = 84.37,
            originalCurrency = "€",
            paymentMethodId = "rev",
        )
        compose.setContent {
            TransactionItem(
                modifier = Modifier.width(320.dp),
                transaction = transaction,
                categories = listOf(CategoryEntity(id = "food", label = "Cibo", icon = "🍽", type = TransactionType.EXPENSE, isCustom = true)),
                currencySymbol = "€",
                isAmountHidden = false,
                onDelete = {},
                onEdit = { _, _ -> },
                locale = Locale.ITALY,
                allPaymentMethods = listOf(PaymentMethodEntity(id = "rev", name = "Revolut", provider = PaymentProvider.REVOLUT)),
            )
        }
    }

    // La card cliccabile fonde i testi: serve il nodo del solo testo, non quello della card
    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        return results.single()
    }

    @Test
    fun longDescriptionStaysOnOneLineWithEllipsis() {
        show()
        val layout = layoutOf(longDescription)
        assertEquals(1, layout.lineCount)
        assertTrue(layout.isLineEllipsized(0))
    }

    @Test
    fun categoryAndPaymentMethodShareOneLine() {
        show("Conad")
        compose.onNodeWithText("Cibo · Revolut").assertExists()
        compose.onNodeWithText("−€ 84,37").assertExists()
    }

    @Test
    fun dateIsNotRepeatedInTheRow() {
        show("Conad")
        assertEquals(0, compose.onAllNodesWithText("08/11/2026").fetchSemanticsNodes().size)
        assertEquals(0, compose.onAllNodesWithText("08", substring = true).fetchSemanticsNodes().size)
    }
}
