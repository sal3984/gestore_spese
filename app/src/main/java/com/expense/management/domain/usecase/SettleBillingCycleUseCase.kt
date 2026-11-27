package com.expense.management.domain.usecase

import com.expense.management.data.BillingCycleEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.CardCycleRules
import com.expense.management.domain.model.CyclePaymentMode
import com.expense.management.domain.model.CycleStatus
import com.expense.management.domain.model.TransactionLabels
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/**
 * Salda i cicli chiusi arrivati alla data di addebito con un solo addebito sul conto collegato:
 * spese meno accrediti, per Amex anche PagoFlex e rate del mese ([CalculateCycleSettlementUseCase]); le rate
 * incluse risultano pagate da quell'addebito. Idempotente: l'addebito ha sourceRef univoco
 * e, se esiste gia', viene solo ricollegato. Un ciclo a zero si chiude senza addebito.
 */
class SettleBillingCycleUseCase(
    private val repository: ExpenseRepository,
    private val labels: TransactionLabels = TransactionLabels.Default,
    private val calculateSettlement: CalculateCycleSettlementUseCase = CalculateCycleSettlementUseCase(repository),
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    suspend operator fun invoke(): Int {
        addCyclesForDueInstallments()
        val toSettle = repository.getBillingCyclesToSettle(today().toString())
        toSettle.forEach { cycle ->
            repository.withTransaction {
                val due = calculateSettlement(cycle)
                val settlement = if (due.amount > 0.0) settlementFor(cycle, due.amount) else null
                repository.markBillingCycleSettled(cycle.id, settlement?.id)
                if (settlement != null) repository.markInstallmentsPaidBy(settlement.id, due.installments)
            }
        }
        return toSettle.size
    }

    /**
     * Una rata PagoFlex si paga con l'addebito del ciclo che scade nel suo mese, ma i cicli nascono con gli
     * acquisti: in un mese senza acquisti Amex il ciclo non c'e'. Per ogni rata scaduta e non pagata si crea il
     * ciclo mancante, gia' chiuso, cosi' entra nell'addebito di oggi (anche rate di mesi in cui l'app era chiusa).
     */
    private suspend fun addCyclesForDueInstallments() {
        val calculateCycle = CalculateBillingCycleUseCase()
        repository.getPendingAmexScheduledPaymentsDueBy(today().toString()).forEach { payment ->
            val plan = repository.getAmexPagoFlexPlanById(payment.planId) ?: return@forEach
            val cardId = repository.getBillingCycleById(plan.statementId)?.paymentMethodId ?: return@forEach
            val dueDate = runCatching { LocalDate.parse(payment.dueDate) }.getOrNull() ?: return@forEach
            val card = repository.getCreditCardDetail(cardId)
            val rules = card?.let { CardCycleRules.fromCardDays(it.closingDay, it.paymentDay) }
            // Carta senza giorni: un ciclo che chiude e scade il giorno della rata
            val dates = rules?.let { calculateCycle.forDueMonth(YearMonth.from(dueDate), it) }
                ?: CalculateBillingCycleUseCase.CycleDates(YearMonth.from(dueDate), dueDate, dueDate)
            repository.insertBillingCycle(
                BillingCycleEntity(
                    id = BillingCycleEntity.idFor(cardId, dates.cycleMonth.toString()),
                    paymentMethodId = cardId,
                    cycleMonth = dates.cycleMonth.toString(),
                    closingDate = dates.closingDate.toString(),
                    dueDate = dates.dueDate.toString(),
                    status = CycleStatus.CLOSED.name,
                    paymentMode = CyclePaymentMode.SALDO.name,
                ),
            )
        }
    }

    private suspend fun settlementFor(cycle: BillingCycleEntity, amount: Double): TransactionEntity {
        val sourceRef = BillingCycleEntity.settlementRef(cycle.id)
        repository.getTransactionBySourceRef(sourceRef)?.let { return it }
        val cardName = repository.getPaymentMethodById(cycle.paymentMethodId)?.name.orEmpty()
        val settlement = TransactionEntity(
            id = UUID.randomUUID().toString(),
            date = cycle.dueDate,
            description = labels.cardCharge(cardName),
            amount = amount,
            categoryId = SETTLEMENT_CATEGORY,
            type = TransactionType.EXPENSE,
            isCreditCard = false,
            effectiveDate = cycle.dueDate,
            originalAmount = amount,
            originalCurrency = "",
            paymentMethodId = repository.getCreditCardDetail(cycle.paymentMethodId)?.linkedPaymentMethodId,
            sourceRef = sourceRef,
        )
        repository.insertTransaction(settlement)
        return settlement
    }

    private companion object {
        const val SETTLEMENT_CATEGORY = "credit_card_payment"
    }
}
