package com.expense.management.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.google.gson.annotations.SerializedName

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
    // Ciclo di fatturazione (billing_cycles.id). Nei backup v2 il campo si chiamava statementId.
    @SerializedName(value = "cycleId", alternate = ["statementId"]) val cycleId: String,
    val carriedForwardDebt: Double,
    val interestCharged: Double = 0.0,
    val interestRate: Double = 0.0,
    val userPaymentChoice: String,
    val paymentAmount: Double = 0.0,
)
