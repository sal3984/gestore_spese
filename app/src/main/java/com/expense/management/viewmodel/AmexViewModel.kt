package com.expense.management.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expense.management.data.ExpenseRepository
import com.expense.management.data.TransactionEntity
import com.expense.management.domain.model.AmexInstallmentStrategy
import com.expense.management.domain.usecase.ApplyAmexPlanRecalculationUseCase
import com.expense.management.domain.usecase.CreatePagoFlexPurchaseUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

sealed interface AmexUiAction {
    /** Acquisto Amex messo su PagoFlex: salva l'acquisto e crea il piano sul suo ciclo. */
    data class AddPagoFlex(
        val purchase: TransactionEntity,
        val installmentCount: Int,
        val startDate: String,
    ) : AmexUiAction

    /** Modifica di un piano PagoFlex dall'estratto carta; [cycleDueDate] e' la scadenza del ciclo del piano. */
    data class RecalculateInstallmentPlan(
        val planId: String,
        val strategy: AmexInstallmentStrategy,
        val cycleDueDate: String,
    ) : AmexUiAction
}

/**
 * Azioni PagoFlex. Dovuto, addebito unico e plafond Amex passano dai cicli di fatturazione
 * (PaymentMethodsViewModel): qui restano solo la creazione e la modifica dei piani.
 */
class AmexViewModel(
    private val repository: ExpenseRepository,
    private val createPagoFlexPurchase: CreatePagoFlexPurchaseUseCase = CreatePagoFlexPurchaseUseCase(repository),
    private val applyPlanRecalculation: ApplyAmexPlanRecalculationUseCase = ApplyAmexPlanRecalculationUseCase(repository),
) : ViewModel() {

    fun onAction(action: AmexUiAction) {
        viewModelScope.launch(Dispatchers.IO) {
            when (action) {
                is AmexUiAction.AddPagoFlex -> createPagoFlexPurchase(action.purchase, action.installmentCount, action.startDate)
                is AmexUiAction.RecalculateInstallmentPlan -> applyPlanRecalculation(action.planId, action.strategy, action.cycleDueDate)
            }
        }
    }
}
