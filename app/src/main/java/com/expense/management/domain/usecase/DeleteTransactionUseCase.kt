package com.expense.management.domain.usecase

import com.expense.management.data.ExpenseRepository
import com.expense.management.data.RecurrenceType
import com.expense.management.domain.model.DeleteType
import com.expense.management.domain.model.InstallmentStatus
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

class DeleteTransactionUseCase(private val repository: ExpenseRepository) {
    /** Cancellazione e ripristino delle rate collegate in una sola transazione. */
    suspend operator fun invoke(transactionId: String, deleteType: DeleteType) = repository.withTransaction {
        val transactionToDelete = repository.getTransactionById(transactionId) ?: return@withTransaction

        when (deleteType) {
            DeleteType.SINGLE -> {
                repository.deleteTransaction(transactionId)
                revertLinkedScheduledPayments(transactionId)
            }
            DeleteType.THIS_AND_SUBSEQUENT -> {
                val groupId = transactionToDelete.groupId
                if (groupId != null && transactionToDelete.recurrenceType != RecurrenceType.NONE) {
                    val transactionsInGroup = repository.getTransactionsByGroupId(groupId)
                        .filter {
                            try {
                                LocalDate.parse(it.effectiveDate, DateTimeFormatter.ISO_LOCAL_DATE) >=
                                    LocalDate.parse(transactionToDelete.effectiveDate, DateTimeFormatter.ISO_LOCAL_DATE)
                            } catch (e: DateTimeParseException) {
                                false
                            }
                        }

                    val idsToDelete = transactionsInGroup.map { it.id }
                    repository.deleteTransactionsByIds(idsToDelete)
                    idsToDelete.forEach { revertLinkedScheduledPayments(it) }
                } else {
                    repository.deleteTransaction(transactionId)
                    revertLinkedScheduledPayments(transactionId)
                }
            }
        }
    }

    private suspend fun revertLinkedScheduledPayments(transactionId: String) {
        val amexPayment = repository.getAmexScheduledPaymentByExpenseTxId(transactionId)
        if (amexPayment != null) {
            repository.revertAmexScheduledPaymentToPending(amexPayment.id)
            val plan = repository.getAmexPagoFlexPlanById(amexPayment.planId)
            if (plan != null) {
                val paidCount = repository.getAmexScheduledPaymentsForPlan(plan.id).count { it.status == InstallmentStatus.PAID }
                repository.updateAmexPagoFlexPaidCount(plan.id, paidCount)
            }
        }
        val genericPayment = repository.getGenericScheduledPaymentByExpenseTxId(transactionId)
        if (genericPayment != null) {
            repository.revertGenericScheduledPaymentToPending(genericPayment.id)
            val paidCount = repository.getScheduledPaymentsByPlan(genericPayment.planId).count { it.status == InstallmentStatus.PAID }
            repository.updateInstallmentPlanPaidCount(genericPayment.planId, paidCount)
        }
    }
}
