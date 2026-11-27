package com.expense.management.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.google.gson.annotations.SerializedName

@Entity(
    tableName = "amex_pagoflex_plans",
    foreignKeys = [
        ForeignKey(
            entity = BillingCycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["cycleId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["transactionId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["cycleId"]),
        Index(value = ["transactionId"], unique = true),
    ],
)
data class AmexPagoFlexPlanEntity(
    @PrimaryKey val id: String,
    // Ciclo di fatturazione (billing_cycles.id). Nei backup v2 il campo si chiamava statementId.
    @SerializedName(value = "cycleId", alternate = ["statementId"]) val cycleId: String,
    val transactionId: String,
    val totalAmount: Double,
    val installmentCount: Int,
    val installmentAmount: Double,
    val paidCount: Int = 0,
    val startDate: String,
    val planType: String = "FIXED_DURATION",
    val initialInstallmentAmount: Double? = null,
)
