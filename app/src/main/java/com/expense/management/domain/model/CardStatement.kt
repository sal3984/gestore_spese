package com.expense.management.domain.model

import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/**
 * Estratto di una carta a saldo: plafond, cicli in attesa di addebito, ciclo in corso e storico.
 */
data class CardStatement(
    val cardId: String,
    val cardName: String,
    val limit: Double,
    val closingDay: Int,
    val paymentDay: Int,
    val exposure: CardExposure,
    val linkedAccountName: String?,
    // CLOSED e PARTIALLY_PAID, dal primo addebito in scadenza
    val upcomingCharges: List<StatementCycle>,
    // OPEN, dal piu' vecchio
    val openCycles: List<StatementCycle>,
    // PAID, dal piu' recente
    val history: List<StatementCycle>,
    // Amex: piani PagoFlex della carta, dal piu' recente; vuoto per le altre carte
    val pagoFlexPlans: List<StatementPagoFlexPlan> = emptyList(),
)

data class StatementCycle(
    val cycleId: String,
    val cycleMonth: YearMonth,
    val closingDate: LocalDate,
    val dueDate: LocalDate,
    val status: CycleStatus,
    // Spese meno accrediti con data fino a oggi
    val total: Double,
    val entries: List<StatementEntry>,
    // Ricorrenze gia' generate con data futura: elencate, non conteggiate
    val scheduledEntries: List<StatementEntry>,
    // Importo dell'addebito sul conto; null se il ciclo non ne ha
    val settledAmount: Double?,
    // Ciclo segnato pagato dalla migration, quando ogni acquisto usciva dal conto da solo
    val settledBeforeUpdate: Boolean,
    // Amex: rate PagoFlex pagate (o da pagare) con l'addebito di questo ciclo, gia' comprese in total
    val installments: List<StatementInstallment> = emptyList(),
) {
    /** Le spese del ciclo sono cambiate dopo l'addebito. */
    val settlementMismatch: Boolean
        get() = settledAmount != null && abs(settledAmount - total) >= CENT / 2

    private companion object {
        const val CENT = 0.01
    }
}

data class StatementEntry(
    val transactionId: String,
    val description: String,
    val date: LocalDate,
    val amount: Double,
    val isCredit: Boolean,
    // Acquisto spostato su PagoFlex: resta nell'elenco ma si paga a rate, non con questo addebito
    val pagoFlex: Boolean = false,
)

/** Rata PagoFlex inclusa nell'addebito di un ciclo. */
data class StatementInstallment(
    val planId: String,
    val description: String,
    val sequenceNumber: Int,
    val installmentCount: Int,
    val dueDate: LocalDate,
    val amount: Double,
)

/** Piano PagoFlex nell'estratto Amex: quanto resta e quando cade la prossima rata. */
data class StatementPagoFlexPlan(
    val planId: String,
    val description: String,
    val totalAmount: Double,
    val installmentCount: Int,
    val paidCount: Int,
    val installmentAmount: Double,
    val remaining: Double,
    val nextDueDate: LocalDate?,
    val strategy: AmexInstallmentStrategy,
    // Data di addebito del ciclo dell'acquisto: base del ricalcolo del piano
    val cycleDueDate: String,
)
