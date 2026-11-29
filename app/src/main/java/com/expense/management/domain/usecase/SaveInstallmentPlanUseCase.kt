package com.expense.management.domain.usecase

import com.expense.management.data.CreditCardInstallmentPlanEntity
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.InstallmentScheduledPaymentEntity
import com.expense.management.domain.model.InstallmentStatus
import java.util.UUID

/**
 * Crea il piano di una carta a rate o, se esiste gia', ci aggiunge l'importo e ridistribuisce il residuo sulle rate
 * indicate. Piano e rate si scrivono in una sola transazione: mai un piano senza rate o con le rate vecchie cancellate.
 * Senza almeno una rata non scrive nulla: l'importo per rata sarebbe infinito e le rate in attesa sparirebbero.
 */
class SaveInstallmentPlanUseCase(private val repository: ExpenseRepository) {

    sealed interface Result {
        data object Saved : Result
        data object InvalidInstallmentCount : Result
    }

    suspend operator fun invoke(
        paymentMethodId: String,
        totalAmount: Double,
        installmentCount: Int,
        installmentAmount: Double,
        startDate: String,
    ): Result {
        if (installmentCount < 1) return Result.InvalidInstallmentCount
        save(paymentMethodId, totalAmount, installmentCount, installmentAmount, startDate)
        return Result.Saved
    }

    private suspend fun save(
        paymentMethodId: String,
        totalAmount: Double,
        installmentCount: Int,
        installmentAmount: Double,
        startDate: String,
    ) = repository.withTransaction {
        val existingPlan = repository.getInstallmentPlanByCard(paymentMethodId)
        if (existingPlan != null) {
            val existingPayments = repository.getScheduledPaymentsByPlan(existingPlan.id)
            val paidCount = existingPayments.count { it.status == InstallmentStatus.PAID }
            val paidAmount = existingPayments.filter { it.status == InstallmentStatus.PAID }.sumOf { it.amount }
            val newTotal = existingPlan.totalAmount + totalAmount
            val residual = newTotal - paidAmount
            val newInstallmentAmount = residual / installmentCount
            repository.insertInstallmentPlan(
                existingPlan.copy(
                    totalAmount = newTotal,
                    installmentCount = paidCount + installmentCount,
                    installmentAmount = newInstallmentAmount,
                ),
            )
            repository.deletePendingScheduledPaymentsByPlan(existingPlan.id)
            repository.insertScheduledPayments(
                scheduledPayments(existingPlan.id, residual, installmentCount, newInstallmentAmount, startDate),
            )
        } else {
            val planId = UUID.randomUUID().toString()
            repository.insertInstallmentPlan(
                CreditCardInstallmentPlanEntity(
                    id = planId,
                    paymentMethodId = paymentMethodId,
                    totalAmount = totalAmount,
                    installmentCount = installmentCount,
                    installmentAmount = installmentAmount,
                    paidCount = 0,
                    startDate = startDate,
                ),
            )
            repository.insertScheduledPayments(
                scheduledPayments(planId, totalAmount, installmentCount, installmentAmount, startDate),
            )
        }
    }

    private fun scheduledPayments(
        planId: String,
        totalAmount: Double,
        installmentCount: Int,
        installmentAmount: Double,
        startDate: String,
    ): List<InstallmentScheduledPaymentEntity> {
        val parts = startDate.split("-")
        val baseYear = parts[0].toIntOrNull() ?: 2024
        val baseMonth = parts[1].toIntOrNull() ?: 1
        val baseDay = (parts[2].toIntOrNull() ?: 1).coerceIn(1, 28)
        return List(installmentCount) { i ->
            val year = baseYear + (baseMonth - 1 + i) / 12
            val month = ((baseMonth - 1 + i) % 12) + 1
            val amount = if (i == installmentCount - 1) {
                totalAmount - (installmentAmount * (installmentCount - 1))
            } else {
                installmentAmount
            }
            InstallmentScheduledPaymentEntity(
                id = UUID.randomUUID().toString(),
                planId = planId,
                dueDate = "%04d-%02d-%02d".format(year, month, baseDay),
                amount = amount,
                status = InstallmentStatus.PENDING,
            )
        }
    }
}
