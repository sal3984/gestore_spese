package com.expense.management.ui.screens

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.R
import com.expense.management.data.CreditCardInstallmentPlanEntity
import com.expense.management.domain.model.ActiveCreditCard
import com.expense.management.domain.model.CreditCardType
import com.expense.management.domain.model.PaymentProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Locale

/** Pagina carta del pager: i pulsanti chiamano l'azione giusta con la carta e il piano giusti. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "it")
class CreditCardPageTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val calls = mutableListOf<String>()

    @Test
    fun anInstallmentCardPaysAndEditsItsNextUnpaidPlan() {
        val card = card(CreditCardType.INSTALLMENT, PaymentProvider.CREDIT_CARD_INSTALLMENT)
        show(
            card,
            plans = listOf(
                CreditCardInstallmentPlanEntity("finito", "c1", 300.0, 3, 100.0, paidCount = 3, startDate = "2026-01-10"),
                CreditCardInstallmentPlanEntity("attivo", "c1", 600.0, 6, 100.0, paidCount = 2, startDate = "2026-09-10"),
            ),
        )

        compose.onNodeWithText(context.getString(R.string.pay_installment)).performClick()
        compose.onNodeWithText(context.getString(R.string.setup_installment_plan)).performClick()

        assertEquals(listOf("paga c1 attivo", "modifica c1 attivo"), calls)
    }

    @Test
    fun anInstallmentCardWithoutPlansOffersToSetOneUp() {
        show(card(CreditCardType.INSTALLMENT, PaymentProvider.CREDIT_CARD_INSTALLMENT), plans = emptyList())

        compose.onNodeWithText(context.getString(R.string.pay_installment)).assertDoesNotExist()
        compose.onNodeWithText(context.getString(R.string.setup_installment_plan)).performClick()

        assertEquals(listOf("nuovo c1"), calls)
    }

    @Test
    fun aRevolvingCardPaysFreely() {
        show(card(CreditCardType.REVOLVING, PaymentProvider.CREDIT_CARD_REVOLVING), plans = emptyList())

        compose.onNodeWithText(context.getString(R.string.pay_installment)).performClick()

        assertEquals(listOf("versa c1"), calls)
    }

    private fun show(card: ActiveCreditCard, plans: List<CreditCardInstallmentPlanEntity>) {
        compose.setContent {
            CreditCardPage(
                card = card,
                summary = null,
                plans = plans,
                scheduledByPlan = emptyMap(),
                currencySymbol = "€",
                isAmountHidden = false,
                locale = Locale.ITALY,
                onPayRevolving = { calls += "versa ${it.id}" },
                onPayInstallment = { c, plan -> calls += "paga ${c.id} ${plan.id}" },
                onEditPlan = { c, plan -> calls += "modifica ${c.id} ${plan.id}" },
                onSetupPlan = { calls += "nuovo ${it.id}" },
                onOpenStatement = { calls += "estratto $it" },
            )
        }
    }

    private fun card(type: CreditCardType, provider: PaymentProvider) = ActiveCreditCard(
        id = "c1",
        name = "Carta",
        provider = provider,
        cardType = type,
        limit = 2000.0,
        closingDay = 0,
        paymentDay = 0,
        linkedPaymentMethodId = "bank1",
    )
}
