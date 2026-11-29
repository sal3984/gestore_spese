package com.expense.management.domain.usecase

import com.expense.management.data.AmexPagoFlexPlanEntity
import com.expense.management.data.AmexPagoFlexScheduledPaymentEntity
import com.expense.management.data.BillingCycleEntity
import com.expense.management.data.TransactionEntity
import com.expense.management.data.TransactionType
import com.expense.management.data.toDomain
import com.expense.management.domain.model.ActiveCreditCard
import com.expense.management.domain.model.AmexInstallmentStrategy
import com.expense.management.domain.model.BillingCycle
import com.expense.management.domain.model.CardStatement
import com.expense.management.domain.model.CreditCardType
import com.expense.management.domain.model.CycleStatus
import com.expense.management.domain.model.InstallmentStatus
import com.expense.management.domain.model.StatementCycle
import com.expense.management.domain.model.StatementEntry
import com.expense.management.domain.model.StatementInstallment
import com.expense.management.domain.model.StatementPagoFlexPlan
import java.time.LocalDate
import kotlin.math.roundToLong

/**
 * Costruisce l'estratto di una carta a saldo o Amex dai suoi cicli, dalle transazioni collegate e dagli
 * addebiti che li hanno saldati. Per Amex il totale del ciclo e' il dovuto ([CalculateAmexCycleDueUseCase]):
 * acquisti spostati su PagoFlex segnati e fuori dal totale, rate del mese elencate e dentro il totale. L'esposizione arriva dalla stessa query della barra in dashboard,
 * cosi' schermata e dashboard mostrano la stessa cifra.
 */
class GetCardStatementUseCase(
    private val calculateCardExposure: CalculateCardExposureUseCase = CalculateCardExposureUseCase(),
) {

    fun execute(
        card: ActiveCreditCard,
        cycles: List<BillingCycleEntity>,
        cycleTransactions: List<TransactionEntity>,
        settlements: List<TransactionEntity>,
        unsettledExposure: Double,
        linkedAccountName: String?,
        today: LocalDate,
        pagoFlexPlans: List<AmexPagoFlexPlanEntity> = emptyList(),
        scheduledPayments: List<AmexPagoFlexScheduledPaymentEntity> = emptyList(),
    ): CardStatement {
        val transactionsByCycle = cycleTransactions.groupBy { it.billingCycleId }
        val settlementsById = settlements.associateBy { it.id }
        val pagoFlex = if (card.cardType == CreditCardType.AMEX_HYBRID) {
            PagoFlex(pagoFlexPlans, scheduledPayments, cycleTransactions.associate { it.id to it.description })
        } else {
            null
        }
        val statementCycles = cycles
            .mapNotNull { it.toDomain() }
            .map { it.toStatementCycle(transactionsByCycle[it.id].orEmpty(), settlementsById, today, pagoFlex) }
        return CardStatement(
            cardId = card.id,
            cardName = card.name,
            limit = card.limit,
            closingDay = card.closingDay,
            paymentDay = card.paymentDay,
            exposure = calculateCardExposure.execute(card.limit, unsettledExposure),
            linkedAccountName = linkedAccountName,
            upcomingCharges = statementCycles
                .filter { it.status == CycleStatus.CLOSED || it.status == CycleStatus.PARTIALLY_PAID }
                .sortedBy { it.dueDate },
            openCycles = statementCycles.filter { it.status == CycleStatus.OPEN }.sortedBy { it.cycleMonth },
            history = statementCycles.filter { it.status == CycleStatus.PAID }.sortedByDescending { it.cycleMonth },
            pagoFlexPlans = pagoFlex?.statementPlans(cycles.associate { it.id to it.dueDate }).orEmpty(),
        )
    }

    /** Piani e rate PagoFlex di una carta Amex, con le descrizioni degli acquisti a cui appartengono. */
    private class PagoFlex(
        val plans: List<AmexPagoFlexPlanEntity>,
        val payments: List<AmexPagoFlexScheduledPaymentEntity>,
        val descriptions: Map<String, String>,
    ) {
        private val plansById = plans.associateBy { it.id }

        /** Vuota se l'acquisto non c'e' piu': il nome generico lo mette la schermata, nella lingua dell'app. */
        fun description(plan: AmexPagoFlexPlanEntity): String = descriptions[plan.transactionId].orEmpty()

        fun installmentsOf(payments: List<AmexPagoFlexScheduledPaymentEntity>): List<StatementInstallment> =
            payments.mapNotNull { payment ->
                val plan = plansById[payment.planId] ?: return@mapNotNull null
                val dueDate = runCatching { LocalDate.parse(payment.dueDate) }.getOrNull() ?: return@mapNotNull null
                StatementInstallment(plan.id, description(plan), payment.sequenceNumber, plan.installmentCount, dueDate, payment.amount)
            }.sortedBy { it.dueDate }

        fun statementPlans(cycleDueDates: Map<String, String>): List<StatementPagoFlexPlan> = plans.map { plan ->
            val planPayments = payments.filter { it.planId == plan.id }
            val pending = planPayments.filter { it.status == InstallmentStatus.PENDING }
            StatementPagoFlexPlan(
                planId = plan.id,
                description = description(plan),
                totalAmount = plan.totalAmount,
                installmentCount = plan.installmentCount,
                paidCount = planPayments.count { it.status != InstallmentStatus.PENDING },
                installmentAmount = plan.installmentAmount,
                remaining = (pending.sumOf { it.amount } * 100).roundToLong() / 100.0,
                nextDueDate = pending.mapNotNull { runCatching { LocalDate.parse(it.dueDate) }.getOrNull() }.minOrNull(),
                strategy = if (plan.planType == FIXED_AMOUNT) {
                    AmexInstallmentStrategy.FixedAmount(plan.initialInstallmentAmount ?: plan.installmentAmount)
                } else {
                    AmexInstallmentStrategy.FixedDuration(plan.installmentCount)
                },
                cycleDueDate = cycleDueDates[plan.cycleId].orEmpty(),
            )
        }.sortedByDescending { it.nextDueDate ?: LocalDate.MIN }
    }

    private fun BillingCycle.toStatementCycle(
        transactions: List<TransactionEntity>,
        settlementsById: Map<String, TransactionEntity>,
        today: LocalDate,
        pagoFlex: PagoFlex?,
    ): StatementCycle {
        val movedPlans = pagoFlex?.plans.orEmpty().filter { it.cycleId == id }
        val movedTransactions = movedPlans.map { it.transactionId }.toSet()
        val entries = transactions.mapNotNull { it.toEntry(it.id in movedTransactions) }.sortedByDescending { it.date }
        val (scheduled, current) = entries.partition { it.date.isAfter(today) }
        val settlement = settlementTransactionId?.let { settlementsById[it] }
        // Le rate di questo addebito: gia' pagate da esso, o ancora da pagare nel mese della scadenza. Ciclo saldato
        // prima dell'aggiornamento: le rate del mese pagate fuori da un addebito di ciclo (riga a parte o nessuna)
        val installmentPayments = when {
            pagoFlex == null -> emptyList()
            settlementTransactionId != null -> pagoFlex.payments.filter { it.expenseTransactionId == settlementTransactionId }
            status == CycleStatus.PAID -> amexDue.installmentsDueWith(
                dueDate,
                pagoFlex.payments.filter { it.status != InstallmentStatus.PENDING && it.expenseTransactionId !in settlementsById },
            )
            else -> amexDue.installmentsDueWith(dueDate, pagoFlex.payments.filter { it.status == InstallmentStatus.PENDING })
        }
        val spending = current.sumOf { if (it.isCredit) -it.amount else it.amount }.toCents()
        val total = if (pagoFlex == null) {
            spending
        } else {
            amexDue.execute(
                purchases = current.filter { !it.isCredit }.sumOf { it.amount },
                credits = current.filter { it.isCredit }.sumOf { it.amount },
                dueDate = dueDate,
                movedPlans = movedPlans,
                scheduledPayments = installmentPayments,
                carriedForward = carriedForward ?: 0.0,
                mode = paymentMode,
                chosenAmount = chosenAmount,
            ).charge
        }
        return StatementCycle(
            cycleId = id,
            cycleMonth = cycleMonth,
            closingDate = closingDate,
            dueDate = dueDate,
            status = status,
            total = total,
            entries = current,
            scheduledEntries = scheduled,
            settledAmount = settlement?.amount,
            // Un ciclo vuoto si salda senza addebito: non e' un ciclo di prima dell'aggiornamento
            settledBeforeUpdate = status == CycleStatus.PAID && settlementTransactionId == null && total > 0.0,
            installments = pagoFlex?.installmentsOf(installmentPayments).orEmpty(),
        )
    }

    private fun TransactionEntity.toEntry(pagoFlex: Boolean): StatementEntry? {
        val date = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
        return StatementEntry(
            transactionId = id,
            description = description,
            date = date,
            amount = amount,
            isCredit = type == TransactionType.INCOME,
            pagoFlex = pagoFlex,
        )
    }

    private fun Double.toCents(): Double = (this * 100).roundToLong() / 100.0

    private companion object {
        const val FIXED_AMOUNT = "FIXED_AMOUNT"
        val amexDue = CalculateAmexCycleDueUseCase()
    }
}
