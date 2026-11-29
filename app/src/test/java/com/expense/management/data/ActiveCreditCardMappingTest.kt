package com.expense.management.data

import com.expense.management.domain.model.CreditCardType
import com.expense.management.domain.model.PaymentProvider
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test

@DisplayName("Carta di credito vista da UI e lavoro automatico")
class ActiveCreditCardMappingTest {

    private fun method(provider: PaymentProvider) = PaymentMethodEntity(id = "c1", name = "Carta", provider = provider)

    private fun detail(cardType: String) = CreditCardDetailEntity(
        paymentMethodId = "c1",
        cardType = cardType,
        limit = 1500.0,
        closingDay = 1,
        paymentDay = 15,
        linkedPaymentMethodId = "bank1",
    )

    @Test
    fun `a card with details carries them`() {
        val card = method(PaymentProvider.CREDIT_CARD_INSTALLMENT).toActiveCreditCard(detail("INSTALLMENT"))

        assertEquals(CreditCardType.INSTALLMENT, card?.cardType)
        assertEquals(1500.0, card?.limit)
        assertEquals("bank1", card?.linkedPaymentMethodId)
    }

    @Test
    fun `a non Amex card without details or with an unknown type is not a card`() {
        assertNull(method(PaymentProvider.CREDIT_CARD_INSTALLMENT).toActiveCreditCard(null))
        assertNull(method(PaymentProvider.CREDIT_CARD_SALDO).toActiveCreditCard(detail("BOH")))
    }

    @Test
    fun `an Amex card without details falls back to the hybrid type`() {
        val card = method(PaymentProvider.CREDIT_CARD_AMEX).toActiveCreditCard(null)

        assertEquals(CreditCardType.AMEX_HYBRID, card?.cardType)
        assertEquals(0, card?.closingDay)
    }

    @Test
    fun `other payment methods are not credit cards`() {
        assertNull(method(PaymentProvider.REVOLUT).toActiveCreditCard(detail("SALDO")))
    }
}
