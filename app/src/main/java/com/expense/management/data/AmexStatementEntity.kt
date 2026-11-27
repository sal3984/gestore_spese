package com.expense.management.data

/**
 * Estratto Amex come lo vedono i chiamanti di prima della v25: non e' piu' una tabella ma una vista letta da
 * billing_cycles (AmexDao), con i totali calcolati dalle transazioni del ciclo e dai piani PagoFlex invece che
 * dai vecchi contatori. id = id del ciclo ("<carta>:<yyyy-MM>"). Temporanea: sparisce con la pulizia (3.7).
 */
data class AmexStatementEntity(
    val id: String,
    val paymentMethodId: String,
    val statementMonth: String,
    val totalExpenses: Double = 0.0,
    val totalPagoflex: Double = 0.0,
    val revolvingBalance: Double = 0.0,
    val paymentMode: String,
    val paymentAmount: Double = 0.0,
    val closingDate: String,
    val paymentDueDate: String,
    val isClosed: Boolean = false,
)
