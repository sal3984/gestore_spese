package com.expense.management.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AmexDao {

    // Estratti Amex (vista su billing_cycles dalla v25): l'inserimento passa da BillingCycleDao.insertCycle

    @Query("$STATEMENT_VIEW ORDER BY c.cycleMonth DESC")
    suspend fun getAllStatements(): List<AmexStatementEntity>

    @Query("$STATEMENT_VIEW AND c.paymentMethodId = :paymentMethodId AND c.cycleMonth = :month LIMIT 1")
    suspend fun getStatementByMonth(paymentMethodId: String, month: String): AmexStatementEntity?

    @Query("$STATEMENT_VIEW AND c.id = :statementId LIMIT 1")
    suspend fun getStatementById(statementId: String): AmexStatementEntity?

    @Query("$STATEMENT_VIEW AND c.paymentMethodId = :paymentMethodId AND c.status != 'PAID' ORDER BY c.cycleMonth DESC LIMIT 1")
    suspend fun getOpenStatementForCard(paymentMethodId: String): AmexStatementEntity?

    @Query("$STATEMENT_VIEW AND c.paymentMethodId = :paymentMethodId ORDER BY c.cycleMonth DESC")
    fun getStatementsForCardFlow(paymentMethodId: String): Flow<List<AmexStatementEntity>>

    @Query("$STATEMENT_VIEW AND c.status != 'PAID' ORDER BY c.cycleMonth DESC")
    suspend fun getNonClosedStatements(): List<AmexStatementEntity>

    @Query("$STATEMENT_VIEW ORDER BY c.cycleMonth DESC")
    fun getAllStatementsFlow(): Flow<List<AmexStatementEntity>>

    @Query("UPDATE billing_cycles SET status = 'PAID' WHERE id = :statementId")
    suspend fun closeStatement(statementId: String)

    @Query(
        "UPDATE billing_cycles SET paymentMode = :mode, " +
            "chosenAmount = CASE WHEN :mode = 'SALDO' THEN NULL ELSE :amount END WHERE id = :statementId",
    )
    suspend fun updateStatementPayment(statementId: String, mode: String, amount: Double)

    @Query("DELETE FROM billing_cycles WHERE id = :statementId")
    suspend fun deleteStatement(statementId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPagoFlexPlan(plan: AmexPagoFlexPlanEntity)

    @Query("SELECT * FROM amex_pagoflex_plans WHERE id = :planId LIMIT 1")
    suspend fun getPagoFlexPlanById(planId: String): AmexPagoFlexPlanEntity?

    @Query("SELECT * FROM amex_pagoflex_plans WHERE cycleId = :statementId ORDER BY startDate ASC")
    suspend fun getPagoFlexPlansForStatement(statementId: String): List<AmexPagoFlexPlanEntity>

    @Query("SELECT * FROM amex_pagoflex_plans ORDER BY startDate ASC")
    suspend fun getAllPagoFlexPlans(): List<AmexPagoFlexPlanEntity>

    @Query("SELECT * FROM amex_pagoflex_plans ORDER BY startDate ASC")
    fun getAllPagoFlexPlansFlow(): Flow<List<AmexPagoFlexPlanEntity>>

    @Query("SELECT * FROM amex_pagoflex_plans WHERE cycleId = :statementId ORDER BY startDate ASC")
    fun getPagoFlexPlansForStatementFlow(statementId: String): Flow<List<AmexPagoFlexPlanEntity>>

    @Query("SELECT * FROM amex_pagoflex_plans WHERE transactionId = :transactionId LIMIT 1")
    suspend fun getPagoFlexPlanByTransaction(transactionId: String): AmexPagoFlexPlanEntity?

    @Query("SELECT afp.* FROM amex_pagoflex_plans afp INNER JOIN billing_cycles c ON afp.cycleId = c.id WHERE c.paymentMethodId = :paymentMethodId ORDER BY afp.startDate ASC")
    suspend fun getPagoFlexPlansForPaymentMethod(paymentMethodId: String): List<AmexPagoFlexPlanEntity>

    @Query("UPDATE amex_pagoflex_plans SET paidCount = :paidCount WHERE id = :planId")
    suspend fun updatePagoFlexPaidCount(planId: String, paidCount: Int)

    @Query("UPDATE amex_pagoflex_plans SET installmentCount = :installmentCount, installmentAmount = :installmentAmount, planType = :planType, initialInstallmentAmount = :initialInstallmentAmount WHERE id = :planId")
    suspend fun updatePagoFlexPlanCalculation(
        planId: String,
        installmentCount: Int,
        installmentAmount: Double,
        planType: String,
        initialInstallmentAmount: Double?,
    )

    @Query("DELETE FROM amex_pagoflex_plans WHERE cycleId = :statementId")
    suspend fun deletePagoFlexPlansForStatement(statementId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAmexScheduledPayments(payments: List<AmexPagoFlexScheduledPaymentEntity>)

    @Query("SELECT * FROM amex_pagoflex_scheduled_payments WHERE planId = :planId ORDER BY sequenceNumber ASC")
    suspend fun getScheduledPaymentsForPlan(planId: String): List<AmexPagoFlexScheduledPaymentEntity>

    @Query("SELECT * FROM amex_pagoflex_scheduled_payments WHERE id = :paymentId LIMIT 1")
    suspend fun getScheduledPaymentById(paymentId: String): AmexPagoFlexScheduledPaymentEntity?

    @Query("SELECT * FROM amex_pagoflex_scheduled_payments ORDER BY dueDate ASC")
    fun getAllScheduledPaymentsFlow(): Flow<List<AmexPagoFlexScheduledPaymentEntity>>

    @Query("SELECT * FROM amex_pagoflex_scheduled_payments ORDER BY dueDate ASC")
    suspend fun getAllScheduledPaymentsList(): List<AmexPagoFlexScheduledPaymentEntity>

    @Query("SELECT * FROM amex_pagoflex_scheduled_payments WHERE planId = :planId ORDER BY sequenceNumber ASC")
    fun getScheduledPaymentsForPlanFlow(planId: String): Flow<List<AmexPagoFlexScheduledPaymentEntity>>

    @Query("SELECT * FROM amex_pagoflex_scheduled_payments WHERE planId = :planId AND status = 'PENDING' ORDER BY sequenceNumber ASC")
    suspend fun getPendingScheduledPaymentsForPlan(planId: String): List<AmexPagoFlexScheduledPaymentEntity>

    @Query("SELECT * FROM amex_pagoflex_scheduled_payments WHERE status = 'PENDING' AND strftime('%Y-%m', dueDate) = :month ORDER BY dueDate ASC")
    suspend fun getPendingScheduledPaymentsForMonth(month: String): List<AmexPagoFlexScheduledPaymentEntity>

    @Query("SELECT * FROM amex_pagoflex_scheduled_payments WHERE status = 'PENDING' AND strftime('%Y-%m', dueDate) = :month ORDER BY dueDate ASC")
    fun getPendingScheduledPaymentsForMonthFlow(month: String): Flow<List<AmexPagoFlexScheduledPaymentEntity>>

    @Query(
        "SELECT * FROM amex_pagoflex_scheduled_payments " +
            "WHERE status = 'PENDING' AND expenseTransactionId IS NULL AND dueDate <= :date " +
            "ORDER BY dueDate ASC",
    )
    suspend fun getPendingScheduledPaymentsDueBy(date: String): List<AmexPagoFlexScheduledPaymentEntity>

    @Query("UPDATE amex_pagoflex_scheduled_payments SET status = 'PAID', expenseTransactionId = :transactionId WHERE id = :paymentId")
    suspend fun markScheduledPaymentAsPaid(paymentId: String, transactionId: String)

    @Query("SELECT * FROM amex_pagoflex_scheduled_payments WHERE expenseTransactionId = :transactionId LIMIT 1")
    suspend fun getScheduledPaymentByExpenseTxId(transactionId: String): AmexPagoFlexScheduledPaymentEntity?

    @Query("UPDATE amex_pagoflex_scheduled_payments SET status = 'PENDING', expenseTransactionId = NULL WHERE id = :paymentId")
    suspend fun revertScheduledPaymentToPending(paymentId: String)

    @Query("UPDATE amex_pagoflex_scheduled_payments SET amount = :amount WHERE id = :paymentId")
    suspend fun updateScheduledPaymentAmount(paymentId: String, amount: Double)

    @Query("UPDATE amex_pagoflex_scheduled_payments SET expenseTransactionId = :transactionId WHERE id = :paymentId")
    suspend fun updateScheduledPaymentExpenseTransactionId(paymentId: String, transactionId: String)

    @Query("DELETE FROM amex_pagoflex_scheduled_payments WHERE planId = :planId AND status = 'PENDING'")
    suspend fun deletePendingScheduledPaymentsForPlan(planId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAmexPlanChange(change: AmexPagoFlexPlanChangeEntity)

    @Query("SELECT * FROM amex_pagoflex_plan_changes")
    suspend fun getAllPlanChanges(): List<AmexPagoFlexPlanChangeEntity>

    @Query("SELECT * FROM amex_pagoflex_plan_changes WHERE planId = :planId ORDER BY changedAt DESC")
    suspend fun getPlanChanges(planId: String): List<AmexPagoFlexPlanChangeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRevolvingState(state: AmexRevolvingStateEntity)

    @Query("SELECT * FROM amex_revolving_balances WHERE cycleId = :statementId LIMIT 1")
    suspend fun getRevolvingStateForStatement(statementId: String): AmexRevolvingStateEntity?

    @Query("SELECT * FROM amex_revolving_balances ORDER BY cycleId ASC")
    suspend fun getAllRevolvingStates(): List<AmexRevolvingStateEntity>

    @Query("SELECT * FROM amex_revolving_balances ORDER BY cycleId ASC")
    fun getAllRevolvingStatesFlow(): Flow<List<AmexRevolvingStateEntity>>

    @Query("UPDATE amex_revolving_balances SET carriedForwardDebt = :debt, interestCharged = :interest WHERE cycleId = :statementId")
    suspend fun updateRevolvingBalance(statementId: String, debt: Double, interest: Double)

    @Query("DELETE FROM amex_revolving_balances WHERE cycleId = :statementId")
    suspend fun deleteRevolvingStateForStatement(statementId: String)

    companion object {
        /**
         * Cicli delle carte Amex nella forma del vecchio amex_statements. totalExpenses = spese del ciclo,
         * totalPagoflex = acquisti del ciclo spostati su PagoFlex: calcolati, non piu' contatori.
         * Va completata con AND/ORDER BY.
         */
        const val STATEMENT_VIEW =
            "SELECT c.id AS id, c.paymentMethodId AS paymentMethodId, c.cycleMonth AS statementMonth, " +
                "(SELECT COALESCE(SUM(t.amount), 0) FROM transactions t WHERE t.billingCycleId = c.id AND t.type = 'expense') AS totalExpenses, " +
                "(SELECT COALESCE(SUM(pl.totalAmount), 0) FROM amex_pagoflex_plans pl WHERE pl.cycleId = c.id) AS totalPagoflex, " +
                "COALESCE(c.carriedForward, 0) AS revolvingBalance, c.paymentMode AS paymentMode, " +
                "COALESCE(c.chosenAmount, 0) AS paymentAmount, c.closingDate AS closingDate, c.dueDate AS paymentDueDate, " +
                "CASE WHEN c.status = 'PAID' THEN 1 ELSE 0 END AS isClosed " +
                "FROM billing_cycles c INNER JOIN payment_methods pm ON pm.id = c.paymentMethodId " +
                "WHERE pm.provider = 'CREDIT_CARD_AMEX'"
    }
}
