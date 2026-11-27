package com.expense.management.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Le descrizioni generate escono nella lingua dell'app, con gli argomenti al posto giusto. */
@RunWith(AndroidJUnit4::class)
class AndroidTransactionLabelsTest {

    private fun labels() = AndroidTransactionLabels(ApplicationProvider.getApplicationContext<Context>())

    private fun all() = labels().let {
        listOf(
            it.cardCharge("Visa"),
            it.cardInstallment("Visa"),
            it.limitRestore("Visa"),
            it.unnamedCard,
            it.futurePayment,
        )
    }

    @Test
    @Config(qualifiers = "it")
    fun italian() {
        assertEquals(
            listOf(
                "Addebito Visa",
                "Rata Visa",
                "[Visa] Ripristino plafond",
                "Carta di credito",
                "(Pagamento futuro)",
            ),
            all(),
        )
    }

    @Test
    @Config(qualifiers = "en")
    fun english() {
        assertEquals(
            listOf(
                "Charge Visa",
                "Installment Visa",
                "[Visa] Limit restored",
                "Credit card",
                "(Future payment)",
            ),
            all(),
        )
    }

    @Test
    @Config(qualifiers = "de")
    fun anyOtherLanguageFallsBackToEnglish() {
        assertEquals("Charge Visa", labels().cardCharge("Visa"))
    }
}
