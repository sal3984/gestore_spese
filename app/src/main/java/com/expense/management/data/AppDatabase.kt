package com.expense.management.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.expense.management.domain.model.CardCycleRules
import com.expense.management.domain.model.CreditCardType
import com.expense.management.domain.usecase.CalculateBillingCycleUseCase
import java.io.File
import java.time.LocalDate
import java.util.UUID

internal const val DATABASE_NAME = "spese_db_v6"
internal const val DATABASE_VERSION = 25

@Database(
    entities = [
        TransactionEntity::class,
        CategoryEntity::class,
        CurrencyRate::class,
        PaymentMethodEntity::class,
        CreditCardDetailEntity::class,
        RevolutDetailEntity::class,
        SatispayDetailEntity::class,
        PaypalDetailEntity::class,
        KlarnaDetailEntity::class,
        DebitCardDetailEntity::class,
        CreditCardInstallmentPlanEntity::class,
        InstallmentScheduledPaymentEntity::class,
        AmexPagoFlexPlanEntity::class,
        AmexPagoFlexScheduledPaymentEntity::class,
        AmexPagoFlexPlanChangeEntity::class,
        AmexRevolvingStateEntity::class,
        BillingCycleEntity::class,
    ],
    version = DATABASE_VERSION,
    exportSchema = true,
)
@TypeConverters(TransactionTypeConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao

    abstract fun categoryDao(): CategoryDao

    abstract fun currencyDao(): CurrencyDao

    abstract fun paymentMethodDao(): PaymentMethodDao

    abstract fun amexDao(): AmexDao

    abstract fun billingCycleDao(): BillingCycleDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `payment_methods` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `provider` TEXT NOT NULL,
                        `isActive` INTEGER NOT NULL DEFAULT 1,
                        `issuer` TEXT DEFAULT NULL,
                        `currency` TEXT DEFAULT NULL,
                        PRIMARY KEY(`id`)
                    )
                """,
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `credit_card_details` (
                        `paymentMethodId` TEXT NOT NULL,
                        `cardType` TEXT NOT NULL,
                        `limit` REAL NOT NULL,
                        `closingDay` INTEGER NOT NULL DEFAULT 0,
                        `paymentDay` INTEGER NOT NULL DEFAULT 0,
                        `interestRate` REAL DEFAULT NULL,
                        `issuer` TEXT DEFAULT NULL,
                        PRIMARY KEY(`paymentMethodId`),
                        FOREIGN KEY(`paymentMethodId`) REFERENCES `payment_methods`(`id`) ON DELETE CASCADE
                    )
                """,
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `revolut_details` (
                        `paymentMethodId` TEXT NOT NULL,
                        `currency` TEXT NOT NULL DEFAULT 'EUR',
                        `iban` TEXT DEFAULT NULL,
                        `accountNumber` TEXT DEFAULT NULL,
                        PRIMARY KEY(`paymentMethodId`),
                        FOREIGN KEY(`paymentMethodId`) REFERENCES `payment_methods`(`id`) ON DELETE CASCADE
                    )
                """,
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `satispay_details` (
                        `paymentMethodId` TEXT NOT NULL,
                        `weeklyBudget` REAL NOT NULL,
                        `sddDay` INTEGER NOT NULL DEFAULT 1,
                        `iban` TEXT DEFAULT NULL,
                        PRIMARY KEY(`paymentMethodId`),
                        FOREIGN KEY(`paymentMethodId`) REFERENCES `payment_methods`(`id`) ON DELETE CASCADE
                    )
                """,
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `paypal_details` (
                        `paymentMethodId` TEXT NOT NULL,
                        `email` TEXT NOT NULL,
                        `bnplInstallmentCount` INTEGER NOT NULL DEFAULT 3,
                        `bnplCycleDays` INTEGER NOT NULL DEFAULT 14,
                        PRIMARY KEY(`paymentMethodId`),
                        FOREIGN KEY(`paymentMethodId`) REFERENCES `payment_methods`(`id`) ON DELETE CASCADE
                    )
                """,
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `klarna_details` (
                        `paymentMethodId` TEXT NOT NULL,
                        `bnplInstallmentCount` INTEGER NOT NULL DEFAULT 4,
                        `bnplCycleDays` INTEGER NOT NULL DEFAULT 30,
                        PRIMARY KEY(`paymentMethodId`),
                        FOREIGN KEY(`paymentMethodId`) REFERENCES `payment_methods`(`id`) ON DELETE CASCADE
                    )
                """,
                )
                db.execSQL(
                    """
                    INSERT INTO `payment_methods` (`id`, `name`, `provider`, `isActive`, `issuer`, `currency`)
                    SELECT `id`, `name`,
                        CASE WHEN `type` = 'SALDO' THEN 'CREDIT_CARD_SALDO' ELSE 'CREDIT_CARD_REVOLVING' END,
                        1, NULL, NULL
                    FROM `credit_cards`
                """,
                )
                db.execSQL(
                    """
                    INSERT INTO `credit_card_details` (`paymentMethodId`, `cardType`, `limit`, `closingDay`, `paymentDay`, `interestRate`, `issuer`)
                    SELECT `id`, `type`, `limit`, `closingDay`, `paymentDay`, NULL, NULL
                    FROM `credit_cards`
                """,
                )
            }
        }

        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `paymentMethodId` TEXT DEFAULT NULL")
                db.execSQL("UPDATE `transactions` SET `paymentMethodId` = `creditCardId` WHERE `creditCardId` IS NOT NULL")
            }
        }

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    INSERT INTO `credit_card_details` (`paymentMethodId`, `cardType`, `limit`, `closingDay`, `paymentDay`)
                    SELECT pm.`id`,
                        CASE WHEN pm.`provider` = 'CREDIT_CARD_SALDO' THEN 'SALDO' ELSE 'REVOLVING' END,
                        0.0, 0, 0
                    FROM `payment_methods` pm
                    LEFT JOIN `credit_card_details` ccd ON pm.`id` = ccd.`paymentMethodId`
                    WHERE (pm.`provider` = 'CREDIT_CARD_SALDO' OR pm.`provider` = 'CREDIT_CARD_REVOLVING')
                        AND ccd.`paymentMethodId` IS NULL
                """,
                )
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `debit_card_details` (
                        `paymentMethodId` TEXT NOT NULL,
                        `issuer` TEXT DEFAULT NULL,
                        `cardNumber` TEXT DEFAULT NULL,
                        `notes` TEXT DEFAULT NULL,
                        PRIMARY KEY(`paymentMethodId`),
                        FOREIGN KEY(`paymentMethodId`) REFERENCES `payment_methods`(`id`) ON DELETE CASCADE
                    )
                """,
                )
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_description ON transactions(description)")
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    UPDATE transactions SET
                        creditCardId = (
                            SELECT t2.creditCardId FROM transactions t2
                            WHERE t2.groupId = transactions.groupId
                            AND t2.id != transactions.id
                            AND t2.creditCardId IS NOT NULL
                            LIMIT 1
                        ),
                        paymentMethodId = (
                            SELECT t2.paymentMethodId FROM transactions t2
                            WHERE t2.groupId = transactions.groupId
                            AND t2.id != transactions.id
                            AND t2.paymentMethodId IS NOT NULL
                            LIMIT 1
                        )
                    WHERE type = 'income'
                        AND creditCardId IS NULL
                        AND paymentMethodId IS NULL
                        AND groupId IS NOT NULL
                    """.trimIndent(),
                )
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE INDEX IF NOT EXISTS index_payment_methods_provider ON payment_methods(provider)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_categories_type ON categories(type)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_transactions_isCreditCard ON transactions(isCreditCard)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_currency_rates_lastUpdatedTimestamp ON currency_rates(lastUpdatedTimestamp)")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `credit_card_installment_plans` (
                        `id` TEXT NOT NULL,
                        `transactionId` TEXT NOT NULL,
                        `paymentMethodId` TEXT NOT NULL,
                        `totalAmount` REAL NOT NULL,
                        `installmentCount` INTEGER NOT NULL,
                        `installmentAmount` REAL NOT NULL,
                        `paidCount` INTEGER NOT NULL,
                        `startDate` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`paymentMethodId`) REFERENCES `payment_methods`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """,
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_credit_card_installment_plans_transactionId` ON `credit_card_installment_plans` (`transactionId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_card_installment_plans_paymentMethodId` ON `credit_card_installment_plans` (`paymentMethodId`)")
            }
        }

        val MIGRATION_17_18 = object : Migration(17, 18) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `credit_card_installment_plans_new` (
                        `id` TEXT NOT NULL,
                        `paymentMethodId` TEXT NOT NULL,
                        `totalAmount` REAL NOT NULL,
                        `installmentCount` INTEGER NOT NULL,
                        `installmentAmount` REAL NOT NULL,
                        `paidCount` INTEGER NOT NULL,
                        `startDate` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`paymentMethodId`) REFERENCES `payment_methods`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT INTO `credit_card_installment_plans_new` (id, paymentMethodId, totalAmount, installmentCount, installmentAmount, paidCount, startDate)
                    SELECT id, paymentMethodId, totalAmount, installmentCount, installmentAmount, paidCount, startDate FROM `credit_card_installment_plans`
                """,
                )
                db.execSQL("DROP TABLE IF EXISTS `credit_card_installment_plans`")
                db.execSQL("ALTER TABLE `credit_card_installment_plans_new` RENAME TO `credit_card_installment_plans`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_credit_card_installment_plans_paymentMethodId` ON `credit_card_installment_plans` (`paymentMethodId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `installment_scheduled_payments` (
                        `id` TEXT NOT NULL,
                        `planId` TEXT NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `status` TEXT NOT NULL DEFAULT 'PENDING',
                        `expenseTransactionId` TEXT DEFAULT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`planId`) REFERENCES `credit_card_installment_plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_installment_scheduled_payments_planId` ON `installment_scheduled_payments` (`planId`)")
                db.query("SELECT id, totalAmount, installmentCount, installmentAmount, paidCount, startDate FROM `credit_card_installment_plans`").use { cursor ->
                    while (cursor.moveToNext()) {
                        val planId = cursor.getString(0)
                        val totalAmount = cursor.getDouble(1)
                        val installmentCount = cursor.getInt(2)
                        val installmentAmount = cursor.getDouble(3)
                        val paidCount = cursor.getInt(4)
                        val startDate = cursor.getString(5)
                        val parts = startDate.split("-")
                        val baseYear = parts.getOrNull(0)?.toIntOrNull() ?: 2024
                        val baseMonth = parts.getOrNull(1)?.toIntOrNull() ?: 1
                        val baseDay = (parts.getOrNull(2)?.toIntOrNull() ?: 1).coerceIn(1, 28)

                        for (i in 0 until installmentCount) {
                            val paymentId = "migrated_${planId}_$i"
                            val year = baseYear + (baseMonth - 1 + i) / 12
                            val month = ((baseMonth - 1 + i) % 12) + 1
                            val day = baseDay.coerceAtMost(28)
                            val dueDate = "%04d-%02d-%02d".format(year, month, day)
                            val status = if (i < paidCount) "PAID" else "PENDING"
                            val amount = if (i == installmentCount - 1) {
                                val regularTotal = installmentAmount * (installmentCount - 1)
                                (totalAmount - regularTotal).coerceAtLeast(0.0)
                            } else {
                                installmentAmount
                            }
                            db.execSQL(
                                "INSERT INTO `installment_scheduled_payments` (" +
                                    "`id`, `planId`, `dueDate`, `amount`, `status`) " +
                                    "VALUES (?, ?, ?, ?, ?)",
                                arrayOf(paymentId, planId, dueDate, amount, status),
                            )
                        }
                    }
                }
            }
        }

        val MIGRATION_18_19 = object : Migration(18, 19) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `amex_statements` (
                        `id` TEXT NOT NULL,
                        `paymentMethodId` TEXT NOT NULL,
                        `statementMonth` TEXT NOT NULL,
                        `totalExpenses` REAL NOT NULL DEFAULT 0,
                        `totalPagoflex` REAL NOT NULL DEFAULT 0,
                        `revolvingBalance` REAL NOT NULL DEFAULT 0,
                        `paymentMode` TEXT NOT NULL,
                        `paymentAmount` REAL NOT NULL DEFAULT 0,
                        `closingDate` TEXT NOT NULL,
                        `paymentDueDate` TEXT NOT NULL,
                        `isClosed` INTEGER NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`paymentMethodId`) REFERENCES `payment_methods`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_amex_statements_paymentMethodId_statementMonth` ON `amex_statements` (`paymentMethodId`, `statementMonth`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `amex_pagoflex_plans` (
                        `id` TEXT NOT NULL,
                        `statementId` TEXT NOT NULL,
                        `transactionId` TEXT NOT NULL,
                        `totalAmount` REAL NOT NULL,
                        `installmentCount` INTEGER NOT NULL,
                        `installmentAmount` REAL NOT NULL,
                        `paidCount` INTEGER NOT NULL,
                        `startDate` TEXT NOT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`statementId`) REFERENCES `amex_statements`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE,
                        FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_amex_pagoflex_plans_statementId` ON `amex_pagoflex_plans` (`statementId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_amex_pagoflex_plans_transactionId` ON `amex_pagoflex_plans` (`transactionId`)")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `amex_revolving_balances` (
                        `id` TEXT NOT NULL,
                        `statementId` TEXT NOT NULL,
                        `carriedForwardDebt` REAL NOT NULL,
                        `interestCharged` REAL NOT NULL DEFAULT 0,
                        `interestRate` REAL NOT NULL DEFAULT 0,
                        `userPaymentChoice` TEXT NOT NULL,
                        `paymentAmount` REAL NOT NULL DEFAULT 0,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`statementId`) REFERENCES `amex_statements`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_amex_revolving_balances_statementId` ON `amex_revolving_balances` (`statementId`)")
            }
        }

        val MIGRATION_19_20 = object : Migration(19, 20) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `amex_pagoflex_scheduled_payments` (
                        `id` TEXT NOT NULL,
                        `planId` TEXT NOT NULL,
                        `sequenceNumber` INTEGER NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `status` TEXT NOT NULL DEFAULT 'PENDING',
                        `expenseTransactionId` TEXT DEFAULT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`planId`) REFERENCES `amex_pagoflex_plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_amex_pagoflex_scheduled_payments_planId` ON `amex_pagoflex_scheduled_payments` (`planId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_amex_pagoflex_scheduled_payments_dueDate` ON `amex_pagoflex_scheduled_payments` (`dueDate`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_amex_pagoflex_scheduled_payments_status` ON `amex_pagoflex_scheduled_payments` (`status`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `amex_pagoflex_plan_changes` (
                        `id` TEXT NOT NULL,
                        `planId` TEXT NOT NULL,
                        `changedAt` TEXT NOT NULL,
                        `previousInstallmentCount` INTEGER NOT NULL,
                        `newInstallmentCount` INTEGER NOT NULL,
                        `previousInstallmentAmount` REAL NOT NULL,
                        `newInstallmentAmount` REAL NOT NULL,
                        `remainingDebtAtChange` REAL NOT NULL,
                        `reason` TEXT DEFAULT NULL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`planId`) REFERENCES `amex_pagoflex_plans`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_amex_pagoflex_plan_changes_planId` ON `amex_pagoflex_plan_changes` (`planId`)")

                db.execSQL("ALTER TABLE `amex_pagoflex_plans` ADD COLUMN `planType` TEXT NOT NULL DEFAULT 'FIXED_DURATION'")
                db.execSQL("ALTER TABLE `amex_pagoflex_plans` ADD COLUMN `initialInstallmentAmount` REAL DEFAULT NULL")

                db.query("SELECT id, totalAmount, installmentCount, installmentAmount, paidCount, startDate FROM `amex_pagoflex_plans`").use { cursor ->
                    while (cursor.moveToNext()) {
                        val planId = cursor.getString(0)
                        val totalAmount = cursor.getDouble(1)
                        val installmentCount = cursor.getInt(2)
                        val installmentAmount = cursor.getDouble(3)
                        val paidCount = cursor.getInt(4)
                        val startDate = cursor.getString(5)
                        val parts = startDate.split("-")
                        val baseYear = parts.getOrNull(0)?.toIntOrNull() ?: 2024
                        val baseMonth = parts.getOrNull(1)?.toIntOrNull() ?: 1
                        val baseDay = (parts.getOrNull(2)?.toIntOrNull() ?: 1).coerceIn(1, 28)

                        for (i in 0 until installmentCount) {
                            val paymentId = "migrated_${planId}_$i" + UUID.randomUUID().toString()
                            val monthOffset = i
                            val year = baseYear + (baseMonth - 1 + monthOffset) / 12
                            val month = ((baseMonth - 1 + monthOffset) % 12) + 1
                            val day = baseDay.coerceAtMost(28)
                            val dueDate = "%04d-%02d-%02d".format(year, month, day)
                            val status = if (i < paidCount) "PAID" else "PENDING"
                            val amount = if (i == installmentCount - 1) {
                                val regularTotal = installmentAmount * (installmentCount - 1)
                                (totalAmount - regularTotal).coerceAtLeast(0.0)
                            } else {
                                installmentAmount
                            }
                            db.execSQL(
                                "INSERT INTO `amex_pagoflex_scheduled_payments` (" +
                                    "`id`, `planId`, `sequenceNumber`, `dueDate`, `amount`, `status`) " +
                                    "VALUES (?, ?, ?, ?, ?, ?)",
                                arrayOf(paymentId, planId, i + 1, dueDate, amount, status),
                            )
                        }
                    }
                }
            }
        }

        val MIGRATION_20_21 = object : Migration(20, 21) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `credit_card_details` ADD COLUMN `linkedPaymentMethodId` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_21_22 = object : Migration(21, 22) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `payment_methods` (`id`, `name`, `provider`, `isActive`, `issuer`, `currency`)
                    SELECT cc.`id`, cc.`name`,
                        CASE WHEN cc.`type` = 'SALDO' THEN 'CREDIT_CARD_SALDO' ELSE 'CREDIT_CARD_REVOLVING' END,
                        1, NULL, NULL
                    FROM `credit_cards` cc
                    LEFT JOIN `payment_methods` pm ON cc.`id` = pm.`id`
                    WHERE pm.`id` IS NULL
                    """.trimIndent(),
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `credit_card_details` (`paymentMethodId`, `cardType`, `limit`, `closingDay`, `paymentDay`)
                    SELECT cc.`id`, cc.`type`, cc.`limit`, cc.`closingDay`, cc.`paymentDay`
                    FROM `credit_cards` cc
                    LEFT JOIN `credit_card_details` ccd ON cc.`id` = ccd.`paymentMethodId`
                    WHERE ccd.`paymentMethodId` IS NULL
                    """.trimIndent(),
                )
                db.execSQL("DROP TABLE IF EXISTS `credit_cards`")
            }
        }

        // Ripara le rate Amex numerate da 0 dalla vecchia MIGRATION_19_20 (build dal 6 al 21 giugno 2026).
        // L'app non scrive mai sequenceNumber 0: un piano con MIN = 0 e' danneggiato, e su un DB sano
        // la query non trova nulla. La numerazione si ricostruisce dall'ordine delle scadenze, perche'
        // un ricalcolo successivo puo' aver gia' rinumerato le sole rate pendenti (es. 0, 2, 3).
        val MIGRATION_22_23 = object : Migration(22, 23) {
            override fun migrate(db: SupportSQLiteDatabase) {
                data class DamagedRow(val id: String, val planId: String, val sequenceNumber: Int, val expenseTransactionId: String?)

                val rows = mutableListOf<DamagedRow>()
                db.query(
                    "SELECT id, planId, sequenceNumber, expenseTransactionId FROM `amex_pagoflex_scheduled_payments` " +
                        "WHERE planId IN (SELECT planId FROM `amex_pagoflex_scheduled_payments` GROUP BY planId HAVING MIN(sequenceNumber) = 0) " +
                        "ORDER BY planId, dueDate, sequenceNumber",
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        rows += DamagedRow(
                            id = cursor.getString(0),
                            planId = cursor.getString(1),
                            sequenceNumber = cursor.getInt(2),
                            expenseTransactionId = if (cursor.isNull(3)) null else cursor.getString(3),
                        )
                    }
                }

                rows.groupBy { it.planId }.values.forEach { planRows ->
                    planRows.forEachIndexed { index, row ->
                        val newSequence = index + 1
                        if (row.sequenceNumber == newSequence) return@forEachIndexed
                        db.execSQL(
                            "UPDATE `amex_pagoflex_scheduled_payments` SET sequenceNumber = ? WHERE id = ?",
                            arrayOf<Any>(newSequence, row.id),
                        )
                        val transactionId = row.expenseTransactionId ?: return@forEachIndexed
                        // La transazione collegata porta lo stesso numero: "Rata Amex N/M" e installmentNumber
                        val oldPrefix = "Rata Amex ${row.sequenceNumber}/"
                        db.execSQL(
                            "UPDATE `transactions` SET installmentNumber = ?, " +
                                "description = CASE WHEN substr(description, 1, ?) = ? " +
                                "THEN ? || substr(description, ?) ELSE description END " +
                                "WHERE id = ? AND installmentNumber = ?",
                            arrayOf<Any>(
                                newSequence,
                                oldPrefix.length,
                                oldPrefix,
                                "Rata Amex $newSequence/",
                                oldPrefix.length + 1,
                                transactionId,
                                row.sequenceNumber,
                            ),
                        )
                    }
                }
            }
        }

        // Cicli di fatturazione: crea billing_cycles, aggiunge a transactions il ciclo e la chiave
        // di idempotenza, e assegna un ciclo ad acquisti e rimborsi gia' salvati con carte a SALDO.
        // Il ciclo si ricalcola dalla data d'acquisto con la regola attuale (giorno di chiusura
        // incluso), non dall'effectiveDate salvata con la regola precedente, e l'effectiveDate
        // diventa la data di addebito del ciclo: spesa e addebito cadono nello stesso mese.
        // Restano senza ciclo: Amex (lo migra la Fase 3 da amex_statements), REVOLVING e
        // INSTALLMENT (semantica del saldo da definire), le entrate generate dall'app
        // (BillingCycleEntity.belongsInCycle) e le carte senza giorni.
        fun migration23To24(today: LocalDate = LocalDate.now()): Migration = object : Migration(23, 24) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `billing_cycles` (
                        `id` TEXT NOT NULL,
                        `paymentMethodId` TEXT NOT NULL,
                        `cycleMonth` TEXT NOT NULL,
                        `closingDate` TEXT NOT NULL,
                        `dueDate` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `paymentMode` TEXT NOT NULL,
                        `chosenAmount` REAL,
                        `settlementTransactionId` TEXT,
                        `carriedForward` REAL,
                        PRIMARY KEY(`id`),
                        FOREIGN KEY(`paymentMethodId`) REFERENCES `payment_methods`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_billing_cycles_paymentMethodId_cycleMonth` " +
                        "ON `billing_cycles` (`paymentMethodId`, `cycleMonth`)",
                )
                db.execSQL(
                    "ALTER TABLE `transactions` ADD COLUMN `billingCycleId` TEXT " +
                        "REFERENCES `billing_cycles`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL",
                )
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `sourceRef` TEXT")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_transactions_billingCycleId` ON `transactions` (`billingCycleId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_transactions_sourceRef` ON `transactions` (`sourceRef`)")
                backfillSaldoBillingCycles(db, today)
            }
        }

        /**
         * Amex sui cicli di fatturazione: ogni estratto diventa un ciclo ([BillingCycleEntity.fromAmexStatement]),
         * gli acquisti Amex vengono assegnati ai cicli, piani PagoFlex e revolving puntano al ciclo (colonna
         * cycleId, FK su billing_cycles) e amex_statements sparisce, con i suoi contatori.
         */
        fun migration24To25(today: LocalDate = LocalDate.now()): Migration = object : Migration(24, 25) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val statementToCycle = convertAmexStatements(db, today)
                backfillAmexBillingCycles(db, today)

                db.execSQL("CREATE TEMP TABLE `statement_cycle_map` (`statementId` TEXT PRIMARY KEY NOT NULL, `cycleId` TEXT NOT NULL)")
                statementToCycle.forEach { (statementId, cycleId) ->
                    db.execSQL("INSERT INTO `statement_cycle_map` (`statementId`, `cycleId`) VALUES (?, ?)", arrayOf(statementId, cycleId))
                }
                // Ricreare la tabella dei piani cancellerebbe a cascata rate e modifiche se le foreign key sono
                // attive: si mettono da parte e si rimettono dopo
                db.execSQL("CREATE TEMP TABLE `saved_amex_scheduled` AS SELECT * FROM `amex_pagoflex_scheduled_payments`")
                db.execSQL("CREATE TEMP TABLE `saved_amex_plan_changes` AS SELECT * FROM `amex_pagoflex_plan_changes`")

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `amex_pagoflex_plans_new` (`id` TEXT NOT NULL, `cycleId` TEXT NOT NULL, " +
                        "`transactionId` TEXT NOT NULL, `totalAmount` REAL NOT NULL, `installmentCount` INTEGER NOT NULL, " +
                        "`installmentAmount` REAL NOT NULL, `paidCount` INTEGER NOT NULL, `startDate` TEXT NOT NULL, " +
                        "`planType` TEXT NOT NULL, `initialInstallmentAmount` REAL, PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`cycleId`) REFERENCES `billing_cycles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                        "FOREIGN KEY(`transactionId`) REFERENCES `transactions`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL(
                    "INSERT INTO `amex_pagoflex_plans_new` SELECT p.`id`, m.`cycleId`, p.`transactionId`, p.`totalAmount`, " +
                        "p.`installmentCount`, p.`installmentAmount`, p.`paidCount`, p.`startDate`, p.`planType`, p.`initialInstallmentAmount` " +
                        "FROM `amex_pagoflex_plans` p INNER JOIN `statement_cycle_map` m ON m.`statementId` = p.`statementId`",
                )
                db.execSQL("DROP TABLE `amex_pagoflex_plans`")
                db.execSQL("ALTER TABLE `amex_pagoflex_plans_new` RENAME TO `amex_pagoflex_plans`")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_amex_pagoflex_plans_cycleId` ON `amex_pagoflex_plans` (`cycleId`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_amex_pagoflex_plans_transactionId` ON `amex_pagoflex_plans` (`transactionId`)")
                db.execSQL("DELETE FROM `amex_pagoflex_scheduled_payments`")
                db.execSQL(
                    "INSERT INTO `amex_pagoflex_scheduled_payments` SELECT * FROM `saved_amex_scheduled` " +
                        "WHERE `planId` IN (SELECT `id` FROM `amex_pagoflex_plans`)",
                )
                // Come i cicli con l'addebito gia' passato (PAID, nessun addebito retroattivo): una rata scaduta prima
                // dell'aggiornamento non entra in nessun addebito nuovo, quindi conta come pagata prima. Stessa regola
                // nel ripristino dei backup v2 (RestoreDataUseCase)
                db.execSQL(
                    "UPDATE `amex_pagoflex_scheduled_payments` SET `status` = 'PAID' WHERE `status` = 'PENDING' AND `dueDate` <= ?",
                    arrayOf(today.toString()),
                )
                db.execSQL(
                    "UPDATE `amex_pagoflex_plans` SET `paidCount` = (SELECT COUNT(*) FROM `amex_pagoflex_scheduled_payments` sp " +
                        "WHERE sp.`planId` = `amex_pagoflex_plans`.`id` AND sp.`status` = 'PAID')",
                )
                db.execSQL("DELETE FROM `amex_pagoflex_plan_changes`")
                db.execSQL(
                    "INSERT INTO `amex_pagoflex_plan_changes` SELECT * FROM `saved_amex_plan_changes` " +
                        "WHERE `planId` IN (SELECT `id` FROM `amex_pagoflex_plans`)",
                )

                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `amex_revolving_balances_new` (`id` TEXT NOT NULL, `cycleId` TEXT NOT NULL, " +
                        "`carriedForwardDebt` REAL NOT NULL, `interestCharged` REAL NOT NULL, `interestRate` REAL NOT NULL, " +
                        "`userPaymentChoice` TEXT NOT NULL, `paymentAmount` REAL NOT NULL, PRIMARY KEY(`id`), " +
                        "FOREIGN KEY(`cycleId`) REFERENCES `billing_cycles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
                db.execSQL(
                    "INSERT INTO `amex_revolving_balances_new` SELECT r.`id`, m.`cycleId`, r.`carriedForwardDebt`, " +
                        "r.`interestCharged`, r.`interestRate`, r.`userPaymentChoice`, r.`paymentAmount` " +
                        "FROM `amex_revolving_balances` r INNER JOIN `statement_cycle_map` m ON m.`statementId` = r.`statementId`",
                )
                db.execSQL("DROP TABLE `amex_revolving_balances`")
                db.execSQL("ALTER TABLE `amex_revolving_balances_new` RENAME TO `amex_revolving_balances`")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_amex_revolving_balances_cycleId` ON `amex_revolving_balances` (`cycleId`)")

                db.execSQL("DROP TABLE `amex_statements`")
                db.execSQL("DROP TABLE `statement_cycle_map`")
                db.execSQL("DROP TABLE `saved_amex_scheduled`")
                db.execSQL("DROP TABLE `saved_amex_plan_changes`")
            }
        }

        /** Un ciclo per ogni estratto Amex; restituisce id estratto -> id ciclo. */
        private fun convertAmexStatements(db: SupportSQLiteDatabase, today: LocalDate): Map<String, String> {
            val statementToCycle = linkedMapOf<String, String>()
            db.query(
                "SELECT `id`, `paymentMethodId`, `statementMonth`, `revolvingBalance`, `paymentMode`, `paymentAmount`, " +
                    "`closingDate`, `paymentDueDate`, `isClosed` FROM `amex_statements`",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val statement = AmexStatementEntity(
                        id = cursor.getString(0),
                        paymentMethodId = cursor.getString(1),
                        statementMonth = cursor.getString(2),
                        revolvingBalance = cursor.getDouble(3),
                        paymentMode = cursor.getString(4),
                        paymentAmount = cursor.getDouble(5),
                        closingDate = cursor.getString(6),
                        paymentDueDate = cursor.getString(7),
                        isClosed = cursor.getInt(8) != 0,
                    )
                    val cycle = BillingCycleEntity.fromAmexStatement(statement, today)
                    insertCycleIfMissing(db, cycle)
                    statementToCycle[statement.id] = cycle.id
                }
            }
            return statementToCycle
        }

        /**
         * Acquisti Amex nei cicli, come per le carte a saldo. Con i giorni della carta configurati il ciclo si
         * ricalcola dalla data d'acquisto (se coincide con un estratto convertito ne prende le date); senza giorni
         * l'acquisto va nel primo estratto convertito che chiude in quella data o dopo.
         */
        private fun backfillAmexBillingCycles(db: SupportSQLiteDatabase, today: LocalDate) {
            val calculateCycle = CalculateBillingCycleUseCase()
            val cyclesByCard = mutableMapOf<String, MutableList<Triple<String, LocalDate, String>>>()
            db.query(
                "SELECT c.`id`, c.`paymentMethodId`, c.`closingDate`, c.`dueDate` FROM `billing_cycles` c " +
                    "INNER JOIN `payment_methods` pm ON pm.`id` = c.`paymentMethodId` WHERE pm.`provider` = 'CREDIT_CARD_AMEX'",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val closing = runCatching { LocalDate.parse(cursor.getString(2)) }.getOrNull() ?: continue
                    cyclesByCard.getOrPut(cursor.getString(1)) { mutableListOf() } += Triple(cursor.getString(0), closing, cursor.getString(3))
                }
            }
            val dueById = cyclesByCard.values.flatten().associate { it.first to it.third }.toMutableMap()
            val assignments = mutableListOf<Array<Any>>()
            db.query(
                "SELECT t.id, t.date, " +
                    "COALESCE(d1.paymentMethodId, d2.paymentMethodId), COALESCE(d1.cardType, d2.cardType), " +
                    "COALESCE(d1.closingDay, d2.closingDay), COALESCE(d1.paymentDay, d2.paymentDay), t.type, t.categoryId " +
                    "FROM `transactions` t " +
                    "LEFT JOIN `credit_card_details` d1 ON d1.paymentMethodId = t.paymentMethodId " +
                    "LEFT JOIN `credit_card_details` d2 ON d2.paymentMethodId = t.creditCardId " +
                    "WHERE t.isCreditCard = 1 AND t.billingCycleId IS NULL",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.isNull(2) || cursor.getString(3) != CreditCardType.AMEX_HYBRID.name) continue
                    if (!BillingCycleEntity.belongsInCycle(cursor.getString(0), cursor.getString(6) == "expense", cursor.getString(7))) continue
                    val purchaseDate = runCatching { LocalDate.parse(cursor.getString(1)) }.getOrNull() ?: continue
                    val paymentMethodId = cursor.getString(2)
                    val rules = CardCycleRules.fromCardDays(cursor.getInt(4), cursor.getInt(5))
                    val cycleId = if (rules != null) {
                        val cycle = BillingCycleEntity.forPurchase(paymentMethodId, calculateCycle.execute(purchaseDate, rules), today)
                        if (cycle.id !in dueById) {
                            insertCycleIfMissing(db, cycle)
                            dueById[cycle.id] = cycle.dueDate
                        }
                        cycle.id
                    } else {
                        cyclesByCard[paymentMethodId].orEmpty()
                            .filter { !it.second.isBefore(purchaseDate) }
                            .minByOrNull { it.second }
                            ?.first ?: continue
                    }
                    assignments += arrayOf(cycleId, dueById.getValue(cycleId), cursor.getString(0))
                }
            }
            assignments.forEach { db.execSQL("UPDATE `transactions` SET `billingCycleId` = ?, `effectiveDate` = ? WHERE `id` = ?", it) }
        }

        private fun insertCycleIfMissing(db: SupportSQLiteDatabase, cycle: BillingCycleEntity) {
            db.execSQL(
                "INSERT OR IGNORE INTO `billing_cycles` (`id`, `paymentMethodId`, `cycleMonth`, `closingDate`, `dueDate`, " +
                    "`status`, `paymentMode`, `chosenAmount`, `settlementTransactionId`, `carriedForward`) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    cycle.id, cycle.paymentMethodId, cycle.cycleMonth, cycle.closingDate, cycle.dueDate, cycle.status,
                    cycle.paymentMode, cycle.chosenAmount, cycle.settlementTransactionId, cycle.carriedForward,
                ),
            )
        }

        private fun backfillSaldoBillingCycles(db: SupportSQLiteDatabase, today: LocalDate) {
            val calculateCycle = CalculateBillingCycleUseCase()
            val cycles = linkedMapOf<String, BillingCycleEntity>()
            val assignments = mutableListOf<Array<Any>>()
            // La carta puo' stare in paymentMethodId (sistema nuovo) o in creditCardId (legacy)
            db.query(
                "SELECT t.id, t.date, " +
                    "COALESCE(d1.paymentMethodId, d2.paymentMethodId), COALESCE(d1.cardType, d2.cardType), " +
                    "COALESCE(d1.closingDay, d2.closingDay), COALESCE(d1.paymentDay, d2.paymentDay), t.type, t.categoryId " +
                    "FROM `transactions` t " +
                    "LEFT JOIN `credit_card_details` d1 ON d1.paymentMethodId = t.paymentMethodId " +
                    "LEFT JOIN `credit_card_details` d2 ON d2.paymentMethodId = t.creditCardId " +
                    "WHERE t.isCreditCard = 1",
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    if (cursor.isNull(2) || cursor.getString(3) != CreditCardType.SALDO.name) continue
                    if (!BillingCycleEntity.belongsInCycle(cursor.getString(0), cursor.getString(6) == "expense", cursor.getString(7))) continue
                    val rules = CardCycleRules.fromCardDays(cursor.getInt(4), cursor.getInt(5)) ?: continue
                    val purchaseDate = runCatching { LocalDate.parse(cursor.getString(1)) }.getOrNull() ?: continue
                    val paymentMethodId = cursor.getString(2)
                    val cycle = BillingCycleEntity.forPurchase(paymentMethodId, calculateCycle.execute(purchaseDate, rules), today)
                    cycles.getOrPut(cycle.id) { cycle }
                    assignments += arrayOf(cycle.id, cycle.dueDate, cursor.getString(0))
                }
            }
            cycles.values.forEach { cycle ->
                db.execSQL(
                    "INSERT INTO `billing_cycles` (`id`, `paymentMethodId`, `cycleMonth`, `closingDate`, `dueDate`, " +
                        "`status`, `paymentMode`) VALUES (?, ?, ?, ?, ?, ?, ?)",
                    arrayOf(cycle.id, cycle.paymentMethodId, cycle.cycleMonth, cycle.closingDate, cycle.dueDate, cycle.status, cycle.paymentMode),
                )
            }
            assignments.forEach { db.execSQL("UPDATE `transactions` SET `billingCycleId` = ?, `effectiveDate` = ? WHERE `id` = ?", it) }
        }

        val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `categories` ADD COLUMN `imageUri` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Crea la nuova tabella credit_cards
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `credit_cards` (
                        `id` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `limit` REAL NOT NULL,
                        `closingDay` INTEGER NOT NULL,
                        `paymentDay` INTEGER NOT NULL,
                        `type` TEXT NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                """,
                )

                // 2. Aggiungi la colonna creditCardId alla tabella transactions
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `creditCardId` TEXT DEFAULT NULL")
            }
        }

        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Aggiungi colonne per la ricorrenza
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `recurrenceType` TEXT NOT NULL DEFAULT 'none'")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `recurrenceEndDate` TEXT DEFAULT NULL")
                db.execSQL("ALTER TABLE `transactions` ADD COLUMN `recurrenceLimit` INTEGER DEFAULT NULL")
            }
        }

        // Getter, non valore: le MIGRATION_* sono dichiarate in ordine sparso nel companion
        val ALL_MIGRATIONS: Array<Migration>
            get() = arrayOf(MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, migration23To24(), migration24To25())

        /**
         * Copia il file del DB prima che Room lo migri, come spese_db_v6.pre-v<versione>.bak.
         * Protegge da una migration che riesce ma scrive dati sbagliati, e in debug dal
         * fallbackToDestructiveMigration: una migration che lancia fa gia' rollback da sola.
         * Resta solo la copia piu' recente. Un errore qui non deve impedire l'avvio.
         */
        internal fun backupBeforeMigration(context: Context, name: String = DATABASE_NAME, targetVersion: Int = DATABASE_VERSION) {
            runCatching {
                val file = context.getDatabasePath(name)
                if (!file.exists()) return
                val version = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                    // Porta nel file principale le scritture rimaste nel WAL, poi copia un file solo
                    db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
                    db.version
                }
                if (version >= targetVersion) return
                val backup = File(file.parentFile, "$name.pre-v$targetVersion.bak")
                if (backup.exists()) return
                file.copyTo(backup)
                file.parentFile
                    ?.listFiles { old -> old.name.startsWith("$name.pre-v") && old.name.endsWith(".bak") && old != backup }
                    ?.forEach { it.delete() }
            }
        }

        fun getDatabase(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                backupBeforeMigration(context.applicationContext)
                val builder = Room
                    .databaseBuilder(
                        context.applicationContext,
                        AppDatabase::class.java,
                        DATABASE_NAME,
                    )
                    .addMigrations(*ALL_MIGRATIONS)
                if ((context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    builder.fallbackToDestructiveMigration(dropAllTables = true)
                }
                builder
                    .build()
                    .also { instance = it }
            }
    }
}
