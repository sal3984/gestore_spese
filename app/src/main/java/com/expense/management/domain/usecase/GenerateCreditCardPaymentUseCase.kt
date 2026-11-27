package com.expense.management.domain.usecase

import com.expense.management.data.CARD_LIMIT_RESTORE_SUFFIX
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.ActiveCreditCard
import com.expense.management.domain.model.TransactionLabels
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

/**
 * Pagamento di una carta: uscita dal conto collegato e ripristino del plafond sulla carta, stesso groupId.
 * Con un [sourceRef] l'uscita e' riconoscibile e non si duplica (es. `installment:<id rata>`).
 */
class GenerateCreditCardPaymentUseCase(private val labels: TransactionLabels = TransactionLabels.Default) {

    fun execute(
        card: ActiveCreditCard,
        paymentAmount: Double,
        paymentDate: LocalDate,
        categories: List<com.expense.management.data.CategoryEntity>,
        sourceRef: String? = null,
    ): List<TransactionEntity> {
        val dateStr = paymentDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val groupId = UUID.randomUUID().toString()
        val expenseCategoryId = categories.find { it.id == "credit_card_payment" }?.id
            ?: categories.firstOrNull { it.type == TransactionType.EXPENSE }?.id
            ?: "other"
        val incomeCategoryId = categories.find { it.id == "credit_card_adjustment" }?.id
            ?: categories.firstOrNull { it.type == TransactionType.INCOME }?.id
            ?: "other"
        val isInstallment = card.cardType == com.expense.management.domain.model.CreditCardType.REVOLVING ||
            card.cardType == com.expense.management.domain.model.CreditCardType.INSTALLMENT

        val baseId = UUID.randomUUID().toString()
        val bankDebit = TransactionEntity(
            id = baseId,
            date = dateStr,
            description = if (isInstallment) labels.cardInstallment(card.name) else labels.cardCharge(card.name),
            amount = paymentAmount,
            categoryId = expenseCategoryId,
            type = TransactionType.EXPENSE,
            isCreditCard = false,
            effectiveDate = dateStr,
            originalAmount = paymentAmount,
            originalCurrency = "",
            creditCardId = null,
            paymentMethodId = card.linkedPaymentMethodId,
            groupId = groupId,
            // Sull'uscita dal conto: l'indice univoco impedisce una seconda uscita per la stessa rata
            sourceRef = sourceRef,
        )

        val creditRestoration = TransactionEntity(
            id = "$baseId$CARD_LIMIT_RESTORE_SUFFIX",
            date = dateStr,
            description = labels.limitRestore(card.name),
            amount = paymentAmount,
            categoryId = incomeCategoryId,
            type = TransactionType.INCOME,
            isCreditCard = true,
            effectiveDate = dateStr,
            originalAmount = paymentAmount,
            originalCurrency = "",
            creditCardId = card.id,
            paymentMethodId = card.id,
            groupId = groupId,
        )

        return listOf(bankDebit, creditRestoration)
    }
}
