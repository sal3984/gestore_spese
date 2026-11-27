package com.expense.management.ui.screens

import android.content.Context
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.R
import com.expense.management.data.CreditCardInstallmentPlanEntity
import com.expense.management.data.InstallmentScheduledPaymentEntity
import com.expense.management.domain.model.ActiveCreditCard
import com.expense.management.domain.model.CreditCardType
import com.expense.management.domain.model.PaymentProvider
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.YearMonth

/** Pager delle carte: le rate future di una carta a rate stanno sotto la sua card, non sopra le altre pagine. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "it")
class DashboardCardPagerTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun upcomingInstallmentsAreStackedBelowTheirCard() {
        val cards = listOf(
            card("rate", "Carta Rate", CreditCardType.INSTALLMENT, PaymentProvider.CREDIT_CARD_INSTALLMENT),
            card("visa", "Visa Prova", CreditCardType.SALDO, PaymentProvider.CREDIT_CARD_SALDO),
        )
        compose.setContent {
            DashboardScreen(
                transactions = emptyList(),
                categories = emptyList(),
                currencySymbol = "€",
                dateFormat = "dd/MM/yyyy",
                earliestMonth = YearMonth.now(),
                currentDashboardMonth = YearMonth.now(),
                onMonthChange = {},
                onDelete = { _, _ -> },
                onEdit = { _, _ -> },
                isAmountHidden = false,
                creditCards = cards,
                installmentPlans = listOf(
                    CreditCardInstallmentPlanEntity("plan1", "rate", 300.0, 3, 100.0, paidCount = 1, startDate = "2026-10-01"),
                ),
                scheduledPayments = listOf(
                    InstallmentScheduledPaymentEntity("p1", "plan1", "2026-12-01", 100.0, "PENDING"),
                    InstallmentScheduledPaymentEntity("p2", "plan1", "2027-01-01", 100.0, "PENDING"),
                ),
            )
        }
        val upcoming = context.getString(R.string.upcoming_installments)
        // Due nodi scorrevoli: la lista della dashboard (il primo) e il pager delle carte
        compose.onAllNodes(hasScrollAction()).onFirst().performScrollToNode(hasText(upcoming))

        val cardBottom = compose.onNodeWithText("Carta Rate").getUnclippedBoundsInRoot().bottom
        val setupBottom = compose.onNodeWithText(context.getString(R.string.setup_installment_plan)).getUnclippedBoundsInRoot().bottom
        val upcomingTop = compose.onNodeWithText(upcoming).getUnclippedBoundsInRoot().top
        assertTrue("rate future ($upcomingTop) sopra la card ($setupBottom)", upcomingTop > setupBottom)
        assertTrue(upcomingTop > cardBottom)
        // La Visa, piu' bassa, sta in alto come la Carta Rate e non a meta' pagina
        val visaTop = compose.onNodeWithText("Visa Prova").getUnclippedBoundsInRoot().top
        val rateTop = compose.onNodeWithText("Carta Rate").getUnclippedBoundsInRoot().top
        assertTrue("Visa a $visaTop, Carta Rate a $rateTop", visaTop.value - rateTop.value < 1f)
    }

    private fun card(id: String, name: String, type: CreditCardType, provider: PaymentProvider) = ActiveCreditCard(
        id = id,
        name = name,
        provider = provider,
        cardType = type,
        limit = 2000.0,
        closingDay = if (type == CreditCardType.SALDO) 5 else 0,
        paymentDay = if (type == CreditCardType.SALDO) 29 else 0,
        linkedPaymentMethodId = null,
    )
}
