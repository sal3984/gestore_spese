package com.expense.management.data

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.expense.management.domain.model.InstallmentStatus
import kotlinx.coroutines.flow.Flow

/** Totali di un ciclo ricavati dalle transazioni collegate: nessun contatore memorizzato. */
data class CycleTotals(
    val purchases: Double,
    val credits: Double,
    val transactionCount: Int,
)

data class CardExposureRow(
    val paymentMethodId: String,
    val exposure: Double,
)

/**
 * Esposizione per carta: per ogni ciclo, spese meno accrediti con data fino a oggi (le
 * ricorrenze future gia' generate non occupano il plafond), meno quanto gia' addebitato.
 * Cicli non saldati: contano per intero. Cicli PAID con addebito: conta solo la parte di spese
 * non ancora addebitata (spesa aggiunta dopo l'addebito), mai un addebito in eccesso.
 * Cicli PAID senza addebito (saldati prima dell'aggiornamento o a zero): non contano.
 * Amex: un acquisto spostato su PagoFlex lascia il ciclo (MOVED_TO_PAGOFLEX) e torna come rate ancora da pagare
 * (riga per carta in fondo); le rate pagate da un addebito ne fanno parte (PAID_INSTALLMENTS). Per le carte a
 * saldo entrambi valgono zero.
 * Compaiono solo le carte con almeno un ciclo, o una rata, che conta.
 */
/** Da sottrarre alle spese di un ciclo: acquisti del ciclo spostati su PagoFlex. */
private const val MOVED_TO_PAGOFLEX =
    "- COALESCE((SELECT SUM(pl.totalAmount) FROM amex_pagoflex_plans pl WHERE pl.cycleId = c.id), 0)"

/** Da aggiungere a un ciclo addebitato: rate PagoFlex pagate dal suo addebito. */
private const val PAID_INSTALLMENTS =
    "COALESCE((SELECT SUM(sp.amount) FROM amex_pagoflex_scheduled_payments sp " +
        "WHERE sp.expenseTransactionId = c.settlementTransactionId), 0)"

/** Da aggiungere a un ciclo non saldato: rate PagoFlex della carta in scadenza nel mese del suo addebito. */
private const val INSTALLMENTS_IN_DUE_MONTH =
    "COALESCE((SELECT SUM(sp.amount) FROM amex_pagoflex_scheduled_payments sp " +
        "JOIN amex_pagoflex_plans pl ON pl.id = sp.planId JOIN billing_cycles pc ON pc.id = pl.cycleId " +
        "WHERE pc.paymentMethodId = c.paymentMethodId AND sp.status = '${InstallmentStatus.PENDING}' " +
        "AND substr(sp.dueDate, 1, 7) = substr(c.dueDate, 1, 7)), 0)"

private const val UNSETTLED_EXPOSURE_BY_CARD =
    "SELECT paymentMethodId, " +
        "SUM(CASE WHEN status != 'PAID' THEN owed WHEN settlementId IS NOT NULL AND owed > 0.005 THEN owed ELSE 0 END) AS exposure " +
        "FROM (" +
        "SELECT c.paymentMethodId AS paymentMethodId, c.status AS status, c.settlementTransactionId AS settlementId, " +
        "COALESCE(SUM(CASE WHEN t.type = 'expense' THEN t.amount WHEN t.type = 'income' THEN -t.amount ELSE 0 END), 0) " +
        "$MOVED_TO_PAGOFLEX + $PAID_INSTALLMENTS - " +
        "COALESCE((SELECT s.amount FROM transactions s WHERE s.id = c.settlementTransactionId), 0) AS owed " +
        "FROM billing_cycles c " +
        "LEFT JOIN transactions t ON t.billingCycleId = c.id AND t.isCreditCard = 1 AND t.date <= :today " +
        "GROUP BY c.id " +
        "UNION ALL " +
        "SELECT c.paymentMethodId, 'OPEN', NULL, COALESCE(SUM(sp.amount), 0) " +
        "FROM amex_pagoflex_scheduled_payments sp " +
        "JOIN amex_pagoflex_plans pl ON pl.id = sp.planId JOIN billing_cycles c ON c.id = pl.cycleId " +
        "WHERE sp.status = '${InstallmentStatus.PENDING}' GROUP BY c.paymentMethodId" +
        ") " +
        "GROUP BY paymentMethodId " +
        "HAVING SUM(CASE WHEN status != 'PAID' OR (settlementId IS NOT NULL AND owed > 0.005) THEN 1 ELSE 0 END) > 0"

/**
 * Prossimo addebito di un ciclo non saldato: spese meno accrediti con data fino a oggi; per Amex meno gli acquisti
 * spostati su PagoFlex, piu' le rate del mese dell'addebito.
 */
data class UnsettledCycleTotalRow(
    val paymentMethodId: String,
    val dueDate: String,
    val amount: Double,
)

data class BillingCycleWithTotals(
    @Embedded val cycle: BillingCycleEntity,
    val purchases: Double,
    val credits: Double,
)

@Dao
interface BillingCycleDao {

    // IGNORE e non REPLACE: REPLACE cancellerebbe la riga e scollegherebbe le transazioni
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCycle(cycle: BillingCycleEntity): Long

    @Query("SELECT * FROM billing_cycles")
    suspend fun getAllCycles(): List<BillingCycleEntity>

    @Query("SELECT * FROM billing_cycles WHERE id = :cycleId LIMIT 1")
    suspend fun getCycleById(cycleId: String): BillingCycleEntity?

    /** Cicli aperti la cui data di chiusura e' passata (il giorno di chiusura e' ancora aperto). */
    @Query("SELECT * FROM billing_cycles WHERE status = 'OPEN' AND closingDate < :today")
    suspend fun getCyclesToClose(today: String): List<BillingCycleEntity>

    @Query("SELECT * FROM billing_cycles WHERE status = 'CLOSED' AND dueDate <= :today ORDER BY dueDate")
    suspend fun getCyclesToSettle(today: String): List<BillingCycleEntity>

    @Query("UPDATE billing_cycles SET status = :status WHERE id = :cycleId")
    suspend fun updateStatus(cycleId: String, status: String)

    @Query("UPDATE billing_cycles SET status = 'PAID', settlementTransactionId = :settlementTransactionId WHERE id = :cycleId")
    suspend fun markSettled(cycleId: String, settlementTransactionId: String?)

    @Query(
        "SELECT " +
            "COALESCE(SUM(CASE WHEN type = 'expense' THEN amount ELSE 0 END), 0) AS purchases, " +
            "COALESCE(SUM(CASE WHEN type = 'income' THEN amount ELSE 0 END), 0) AS credits, " +
            "COUNT(*) AS transactionCount " +
            "FROM transactions WHERE billingCycleId = :cycleId AND isCreditCard = 1",
    )
    suspend fun getCycleTotals(cycleId: String): CycleTotals

    /** Cicli non ancora saldati della carta (OPEN, CLOSED, PARTIALLY_PAID), dal piu' vecchio. */
    @Query(
        "SELECT c.*, " +
            "COALESCE(SUM(CASE WHEN t.type = 'expense' THEN t.amount ELSE 0 END), 0) AS purchases, " +
            "COALESCE(SUM(CASE WHEN t.type = 'income' THEN t.amount ELSE 0 END), 0) AS credits " +
            "FROM billing_cycles c " +
            "LEFT JOIN transactions t ON t.billingCycleId = c.id AND t.isCreditCard = 1 " +
            "WHERE c.paymentMethodId = :paymentMethodId AND c.status != 'PAID' " +
            "GROUP BY c.id ORDER BY c.cycleMonth",
    )
    suspend fun getUnsettledCyclesWithTotals(paymentMethodId: String): List<BillingCycleWithTotals>

    @Query("SELECT * FROM billing_cycles WHERE paymentMethodId = :paymentMethodId ORDER BY cycleMonth DESC")
    fun getCyclesForCardFlow(paymentMethodId: String): Flow<List<BillingCycleEntity>>

    /** Acquisti e accrediti collegati ai cicli della carta. */
    @Query(
        "SELECT t.* FROM transactions t JOIN billing_cycles c ON t.billingCycleId = c.id " +
            "WHERE c.paymentMethodId = :paymentMethodId AND t.isCreditCard = 1",
    )
    fun getCycleTransactionsForCardFlow(paymentMethodId: String): Flow<List<TransactionEntity>>

    /** Addebiti sul conto che hanno saldato i cicli della carta. */
    @Query(
        "SELECT s.* FROM transactions s JOIN billing_cycles c ON s.id = c.settlementTransactionId " +
            "WHERE c.paymentMethodId = :paymentMethodId",
    )
    fun getSettlementsForCardFlow(paymentMethodId: String): Flow<List<TransactionEntity>>

    @Query(
        "SELECT c.paymentMethodId AS paymentMethodId, c.dueDate AS dueDate, " +
            "COALESCE(SUM(CASE WHEN t.type = 'expense' THEN t.amount WHEN t.type = 'income' THEN -t.amount ELSE 0 END), 0) " +
            "$MOVED_TO_PAGOFLEX + $INSTALLMENTS_IN_DUE_MONTH AS amount " +
            "FROM billing_cycles c " +
            "LEFT JOIN transactions t ON t.billingCycleId = c.id AND t.isCreditCard = 1 AND t.date <= :today " +
            "WHERE c.status != 'PAID' " +
            "GROUP BY c.id",
    )
    fun getUnsettledCycleTotalsFlow(today: String): Flow<List<UnsettledCycleTotalRow>>

    /**
     * Cicli delle carte a saldo chiusi prima dell'aggiornamento (o di un ripristino): PAID senza addebito sul conto.
     * La versione vecchia toglieva dal conto le loro spese alla data di addebito; qui tornano come addebito di quel
     * giorno, solo per lo storico del conto. Amex escluso: nel modello vecchio i suoi pagamenti sono gia' righe sul conto.
     */
    @Query(
        "SELECT c.paymentMethodId AS paymentMethodId, c.dueDate AS dueDate, " +
            "COALESCE(SUM(CASE WHEN t.type = 'expense' THEN t.amount WHEN t.type = 'income' THEN -t.amount ELSE 0 END), 0) AS amount " +
            "FROM billing_cycles c " +
            "JOIN payment_methods pm ON pm.id = c.paymentMethodId " +
            "LEFT JOIN transactions t ON t.billingCycleId = c.id AND t.isCreditCard = 1 " +
            "WHERE c.status = 'PAID' AND c.settlementTransactionId IS NULL AND pm.provider = 'CREDIT_CARD_SALDO' " +
            "GROUP BY c.id",
    )
    fun getPreUpdateSaldoCycleTotalsFlow(): Flow<List<UnsettledCycleTotalRow>>

    @Query(UNSETTLED_EXPOSURE_BY_CARD)
    fun getUnsettledExposureByCardFlow(today: String): Flow<List<CardExposureRow>>

    @Query(UNSETTLED_EXPOSURE_BY_CARD)
    suspend fun getUnsettledExposureByCard(today: String): List<CardExposureRow>
}
