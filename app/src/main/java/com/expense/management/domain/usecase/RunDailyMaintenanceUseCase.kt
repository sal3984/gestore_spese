package com.expense.management.domain.usecase

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Lavoro giornaliero dei conti: rate scadute delle carte a rate, poi chiusura dei cicli, poi addebito di quelli
 * arrivati alla scadenza. Lo eseguono sia l'apertura dell'app sia il worker giornaliero: un solo giro alla volta
 * nel processo, cosi' i due non si sovrappongono. Ogni passo recupera anche i mesi arretrati.
 */
class RunDailyMaintenanceUseCase(
    private val syncInstallmentOutflows: SyncInstallmentOutflowsUseCase,
    private val closeBillingCycles: CloseBillingCycleUseCase,
    private val settleBillingCycles: SettleBillingCycleUseCase,
    private val assignBillingCycle: AssignBillingCycleUseCase? = null,
) {
    data class Result(val installmentsPaid: Int, val cyclesClosed: Int, val cyclesSettled: Int)

    suspend operator fun invoke(): Result = lock.withLock {
        // Prima di saldare: una ricarica vecchia rimasta nel ciclo ne abbatterebbe l'addebito
        assignBillingCycle?.releaseLegacyCardRecharges()
        val installments = syncInstallmentOutflows()
        // Prima si chiudono i cicli, poi si saldano quelli arrivati all'addebito
        val closed = closeBillingCycles()
        val settled = settleBillingCycles()
        Result(installments, closed, settled)
    }

    private companion object {
        val lock = Mutex()
    }
}
