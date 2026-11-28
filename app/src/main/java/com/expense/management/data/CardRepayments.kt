package com.expense.management.data

/** Suffisso dell'id del ripristino plafond: `<id uscita dal conto>_restore` (GenerateCreditCardPaymentUseCase). */
const val CARD_LIMIT_RESTORE_SUFFIX = "_restore"

/** Suffisso della riga in uscita dal conto ("Future Payment") di una ricarica con la carta della versione vecchia. */
const val LEGACY_MIRROR_SUFFIX = "_mirror"

/** Riga sulla carta che ripristina il plafond quando il conto paga una rata o un versamento della carta. */
val TransactionEntity.isCardLimitRestore: Boolean
    get() = isCreditCard && type == TransactionType.INCOME && id.endsWith(CARD_LIMIT_RESTORE_SUFFIX)

/**
 * Toglie i pagamenti delle carte a rate e revolving: uscita dal conto + ripristino del plafond. Sono un giroconto tra
 * conto e carta, come l'addebito di un ciclo: l'acquisto e' gia' contato come spesa quando e' fatto sulla carta, quindi
 * report ed export li escludono (contarli gonfierebbe Entrate e Uscite della stessa cifra).
 * L'uscita si riconosce dal ripristino che porta il suo id: senza ripristino, un'uscita resta una spesa normale.
 */
fun List<TransactionEntity>.withoutCardRepayments(): List<TransactionEntity> {
    val repaymentIds = filter { it.isCardLimitRestore }.map { it.id.removeSuffix(CARD_LIMIT_RESTORE_SUFFIX) }.toSet()
    val mirroredIds = filter { it.id.endsWith(LEGACY_MIRROR_SUFFIX) && !it.isCreditCard }.map { it.id.removeSuffix(LEGACY_MIRROR_SUFFIX) }.toSet()
    if (repaymentIds.isEmpty() && mirroredIds.isEmpty()) return this
    return filterNot {
        it.isCardLimitRestore ||
            (!it.isCreditCard && it.id in repaymentIds) ||
            // Ricarica con la carta della versione vecchia: l'entrata sulla carta e' un giroconto verso chi riceve i soldi;
            // la sua uscita dal conto (riga _mirror alla data di addebito) resta, come nella dashboard
            (it.isCreditCard && it.type == TransactionType.INCOME && it.id in mirroredIds)
    }
}
