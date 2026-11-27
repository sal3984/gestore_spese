package com.expense.management.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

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
    // Dalla v25 punta al ciclo di fatturazione (billing_cycles.id), non piu' ad amex_statements.
    // Il nome della proprieta' resta statementId fino alla pulizia della Fase 3 (3.7).
    @ColumnInfo(name = "cycleId") val statementId: String,
    val transactionId: String,
    val totalAmount: Double,
    val installmentCount: Int,
    val installmentAmount: Double,
    val paidCount: Int = 0,
    val startDate: String,
    val planType: String = "FIXED_DURATION",
    val initialInstallmentAmount: Double? = null,
)
