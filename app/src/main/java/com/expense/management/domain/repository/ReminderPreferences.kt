package com.expense.management.domain.repository

/**
 * Preferenze dei promemoria degli addebiti: le Impostazioni le scrivono, il lavoro in background le legge.
 * Una sola porta per tutti, cosi' nessuno ripete a mano nomi di file e chiavi.
 */
interface ReminderPreferences {
    var chargeRemindersEnabled: Boolean

    /** Cicli gia' avvisati e ancora nella finestra del promemoria. */
    var remindedCycleIds: Set<String>

    /** Simbolo della valuta scelto dall'utente, per l'importo nella notifica. */
    val currencySymbol: String

    /** Importi nascosti nell'app: nascosti anche nella notifica. */
    val isAmountHidden: Boolean
}
