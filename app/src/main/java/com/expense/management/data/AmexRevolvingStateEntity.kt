package com.expense.management.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "amex_revolving_balances",
    foreignKeys = [
        ForeignKey(
            entity = BillingCycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["cycleId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["cycleId"], unique = true),
    ],
)
data class AmexRevolvingStateEntity(
    @PrimaryKey val id: String,
    // Dalla v25 punta al ciclo di fatturazione (billing_cycles.id), non piu' ad amex_statements.
    // Il nome della proprieta' resta statementId fino alla pulizia della Fase 3 (3.7).
    @ColumnInfo(name = "cycleId") val statementId: String,
    val carriedForwardDebt: Double,
    val interestCharged: Double = 0.0,
    val interestRate: Double = 0.0,
    val userPaymentChoice: String,
    val paymentAmount: Double = 0.0,
)
