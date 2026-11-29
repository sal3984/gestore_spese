package com.expense.management.domain.model

/**
 * Stato di una rata (piani delle carte a rate e piani PagoFlex), cosi' come e' salvato nella colonna `status`.
 * Costanti `const` e non enum: servono anche dentro le query Room. Lo stato dei cicli e' [CycleStatus].
 */
object InstallmentStatus {
    const val PENDING = "PENDING"
    const val PAID = "PAID"
}
