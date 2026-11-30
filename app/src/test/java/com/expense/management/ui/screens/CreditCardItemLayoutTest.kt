package com.expense.management.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.expense.management.R
import com.expense.management.domain.model.CreditCardType
import com.expense.management.domain.model.CycleCharge
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/** Card di una carta a saldo: prossimo addebito e disponibile leggibili anche su uno schermo stretto. */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "it")
class CreditCardItemLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun nextChargeAndAvailableCreditSitOnTheirOwnLines() {
        compose.setContent {
            CreditCardItem(
                // Larghezza della card su un telefono stretto, con il pager che lascia vedere le carte vicine
                modifier = Modifier.width(300.dp),
                name = "Carta Che Banca",
                limit = 1500.0,
                spent = 182.8,
                progress = 0.12f,
                currencySymbol = "€",
                isAmountHidden = false,
                type = CreditCardType.SALDO,
                locale = Locale.ITALY,
                availableCredit = 1317.2,
                nextCharge = CycleCharge("card", LocalDate.of(2026, 12, 15), 182.8),
            )
        }
        val charge = compose.onNodeWithText(context.getString(R.string.card_next_charge, "15/12", "€ 182,80")).getUnclippedBoundsInRoot()
        val available = compose.onNodeWithText(context.getString(R.string.card_available, "€ 1.317,20")).getUnclippedBoundsInRoot()

        assertTrue("disponibile sotto il prossimo addebito", available.top >= charge.bottom)
        // Una riga sola: non spezzato lettera per lettera
        assertTrue("disponibile alto ${available.bottom - available.top}", (available.bottom - available.top).value < 2 * (charge.bottom - charge.top).value)
    }
}
