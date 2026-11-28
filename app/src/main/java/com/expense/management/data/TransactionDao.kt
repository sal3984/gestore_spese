package com.expense.management.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY effectiveDate ASC")
    fun getAllFlow(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE effectiveDate >= :startDate AND effectiveDate <= :endDate ORDER BY effectiveDate ASC")
    fun getBetweenFlow(startDate: String, endDate: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY date DESC")
    suspend fun getAllList(): List<TransactionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(transaction: TransactionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(transactions: List<TransactionEntity>)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM transactions WHERE groupId = :groupId")
    suspend fun deleteByGroupId(groupId: String)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE sourceRef = :sourceRef LIMIT 1")
    suspend fun getBySourceRef(sourceRef: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE billingCycleId IS NULL AND isCreditCard = 1")
    suspend fun getCardTransactionsWithoutCycle(): List<TransactionEntity>

    @Query("UPDATE transactions SET billingCycleId = :cycleId, effectiveDate = :dueDate WHERE id = :id")
    suspend fun setBillingCycle(id: String, cycleId: String, dueDate: String)

    /**
     * Ricariche con la carta del modello vecchio: entrata sulla carta con la sua riga `<id>_mirror` in uscita dal conto
     * ("Future Payment") alla data di addebito. Solo quelle ancora collegate a un ciclo.
     */
    @Query(
        "SELECT t.* FROM transactions t JOIN transactions m ON m.id = t.id || '_mirror' " +
            "WHERE t.isCreditCard = 1 AND t.type = 'income' AND t.billingCycleId IS NOT NULL " +
            "AND m.isCreditCard = 0 AND m.type = 'expense'",
    )
    suspend fun getLegacyCardRechargesInCycles(): List<TransactionEntity>

    @Query("UPDATE transactions SET billingCycleId = NULL, effectiveDate = date WHERE id = :id")
    suspend fun detachFromCycle(id: String)

    @Query("SELECT * FROM transactions WHERE groupId = :groupId")
    suspend fun getByGroupId(groupId: String): List<TransactionEntity>

    @Query("SELECT DISTINCT description FROM transactions WHERE description LIKE :query || '%' LIMIT 5")
    suspend fun getDescriptionSuggestions(query: String): List<String>

    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Query("UPDATE transactions SET creditCardId = NULL WHERE creditCardId = :cardId")
    suspend fun nullifyCreditCardId(cardId: String)

    @Query("UPDATE transactions SET paymentMethodId = NULL WHERE paymentMethodId = :methodId")
    suspend fun nullifyPaymentMethodId(methodId: String)

    @Query("SELECT categoryId FROM transactions WHERE type = :type GROUP BY categoryId ORDER BY COUNT(*) DESC LIMIT :limit")
    fun getTopCategoryIds(type: TransactionType, limit: Int): Flow<List<String>>
}
