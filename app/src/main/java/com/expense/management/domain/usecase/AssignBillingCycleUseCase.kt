package com.expense.management.domain.usecase

import com.expense.management.data.BillingCycleEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.domain.model.ActiveCreditCard
import com.expense.management.domain.model.CardCycleRules
import java.time.LocalDate

/**
 * Collega un acquisto al ciclo di fatturazione della sua carta, creando il ciclo se manca, e ne
 * porta l'effectiveDate alla data di addebito del ciclo: la spesa cade nel mese in cui il conto
 * paga il ciclo, anche per le rate salvate senza ritardo carta.
 * Stesse regole dei backfill delle migration 23->24 e 24->25: spese e rimborsi lato carta su carte a SALDO
 * e Amex con giorni configurati, ciclo ricalcolato dalla data d'acquisto. Ogni altra transazione
 * esce senza ciclo, anche se ne aveva uno (es. spesa spostata su un'altra carta).
 */
class AssignBillingCycleUseCase(
    private val repository: ExpenseRepository,
    private val today: () -> LocalDate = { LocalDate.now() },
) {
    private val calculateCycle = CalculateBillingCycleUseCase()

    suspend operator fun invoke(transaction: TransactionEntity): TransactionEntity {
        val cycle = cycleFor(transaction)
        if (cycle != null) repository.insertBillingCycle(cycle)
        if (cycle == null) return transaction.copy(billingCycleId = null)
        return transaction.copy(billingCycleId = cycle.id, effectiveDate = cycle.dueDate)
    }

    /**
     * Ricariche con la carta salvate dalla versione vecchia (entrata sulla carta + riga `_mirror` "Future Payment" in
     * uscita dal conto alla data di addebito): l'uscita c'e' gia' sul conto, quindi non sono un rimborso del ciclo.
     * Collegate a un ciclo ne abbatterebbero l'addebito (es. Sky sparisce). Le stacca: dopo un ripristino o
     * un aggiornamento fatti prima di questa regola. Idempotente.
     */
    suspend fun releaseLegacyCardRecharges(): Int = repository.withTransaction {
        val recharges = repository.getLegacyCardRechargesInCycles()
        recharges.forEach { repository.detachTransactionFromCycle(it.id) }
        recharges.size
    }

    /** Collega gli acquisti rimasti senza ciclo, es. dopo un ripristino da backup. */
    suspend fun assignMissing(): Int {
        var assigned = 0
        for (transaction in repository.getCardTransactionsWithoutCycle()) {
            val cycle = cycleFor(transaction) ?: continue
            repository.insertBillingCycle(cycle)
            repository.setTransactionBillingCycle(transaction.id, cycle.id, cycle.dueDate)
            assigned++
        }
        return assigned
    }

    private suspend fun cycleFor(transaction: TransactionEntity): BillingCycleEntity? {
        if (!transaction.isCreditCard) return null
        if (!BillingCycleEntity.belongsInCycle(transaction.id, transaction.type == TransactionType.EXPENSE, transaction.categoryId)) return null
        // Ricarica del modello vecchio: la sua uscita e' la riga _mirror sul conto, non l'addebito del ciclo
        if (transaction.type == TransactionType.INCOME && repository.getTransactionById(transaction.id + LEGACY_MIRROR_SUFFIX) != null) return null
        // La carta puo' stare in paymentMethodId (sistema nuovo) o in creditCardId (legacy)
        val card = listOfNotNull(transaction.paymentMethodId, transaction.creditCardId)
            .firstNotNullOfOrNull { repository.getCreditCardDetail(it) }
            ?: return null
        if (ActiveCreditCard.CYCLE_CARD_TYPES.none { it.name == card.cardType }) return null
        val rules = CardCycleRules.fromCardDays(card.closingDay, card.paymentDay) ?: return null
        val purchaseDate = runCatching { LocalDate.parse(transaction.date) }.getOrNull() ?: return null
        return BillingCycleEntity.forPurchase(card.paymentMethodId, calculateCycle.execute(purchaseDate, rules), today())
    }

    private companion object {
        const val LEGACY_MIRROR_SUFFIX = "_mirror"
    }
}
