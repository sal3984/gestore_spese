package com.expense.management.domain.usecase

import com.expense.management.data.ExpenseRepository
import com.expense.management.data.TransactionEntity

class SaveTransactionUseCase(
    private val repository: ExpenseRepository,
    private val assignBillingCycle: AssignBillingCycleUseCase = AssignBillingCycleUseCase(repository),
) {
    /** Ciclo creato e transazione salvata in una sola transazione: un errore a meta' non lascia cicli orfani. */
    suspend operator fun invoke(transaction: TransactionEntity) = repository.withTransaction {
        val existingTransaction = repository.getTransactionById(transaction.id)

        if (existingTransaction != null && transaction.groupId != null && (transaction.totalInstallments ?: 1) > 1) {
            if (existingTransaction.categoryId != transaction.categoryId) {
                val transactionsInGroup = repository.getTransactionsByGroupId(transaction.groupId)
                repository.updateTransactionsCategory(
                    transactionsInGroup.map { it.copy(categoryId = transaction.categoryId) },
                )
            } else {
                repository.insertTransaction(assignBillingCycle(transaction))
            }
        } else {
            repository.insertTransaction(assignBillingCycle(transaction))
        }
    }
}
