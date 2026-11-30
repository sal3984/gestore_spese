package com.expense.management.ui.screens.amex

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expense.management.R
import com.expense.management.domain.model.AmexInstallmentStrategy
import com.expense.management.ui.format.formatMoney
import com.expense.management.utils.parseAmountInput
import kotlin.math.ceil
import kotlin.math.round
import androidx.compose.ui.text.intl.Locale as ComposeLocale

@Composable
fun AmexInstallmentSetupDialog(
    totalAmount: Double,
    currencySymbol: String = "€",
    initialStrategy: AmexInstallmentStrategy? = null,
    onConfirm: (AmexInstallmentStrategy) -> Unit,
    onDismiss: () -> Unit,
) {
    val isFixedAmount = initialStrategy is AmexInstallmentStrategy.FixedAmount
    var mode by remember(initialStrategy) { mutableStateOf(if (isFixedAmount) Mode.FIXED_AMOUNT else Mode.FIXED_DURATION) }
    var amountInput by remember(initialStrategy) {
        mutableStateOf(
            (initialStrategy as? AmexInstallmentStrategy.FixedAmount)?.amount?.toDisplayString() ?: "",
        )
    }
    var durationInput by remember(initialStrategy) {
        mutableStateOf(
            (initialStrategy as? AmexInstallmentStrategy.FixedDuration)?.months?.toString() ?: "",
        )
    }

    val locale = ComposeLocale.current.platformLocale
    val parsedAmount = parseAmountInput(amountInput)
    val parsedDuration = durationInput.toIntOrNull()

    val counterpart = when (mode) {
        Mode.FIXED_AMOUNT -> {
            parsedAmount?.takeIf { it > 0 }?.let {
                val months = ceil(totalAmount / it).toInt()
                pluralStringResource(R.plurals.amex_installment_months, months, months)
            } ?: ""
        }
        Mode.FIXED_DURATION -> {
            parsedDuration?.takeIf { it > 0 }?.let {
                stringResource(R.string.amex_installment_per_month, formatMoney((totalAmount / it).roundTo2(), currencySymbol, locale))
            } ?: ""
        }
    }

    val isValid = when (mode) {
        Mode.FIXED_AMOUNT -> parsedAmount != null && parsedAmount > 0
        Mode.FIXED_DURATION -> parsedDuration != null && parsedDuration > 0
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.amex_setup_plan_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.amex_total_amount, formatMoney(totalAmount.roundTo2(), currencySymbol, locale)),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Spacer(Modifier.height(16.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.selectable(
                            selected = mode == Mode.FIXED_AMOUNT,
                            role = Role.RadioButton,
                            onClick = { mode = Mode.FIXED_AMOUNT },
                        ),
                    ) {
                        RadioButton(
                            selected = mode == Mode.FIXED_AMOUNT,
                            onClick = null,
                        )
                        Text(stringResource(R.string.amex_installment_amount), style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.width(16.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.selectable(
                            selected = mode == Mode.FIXED_DURATION,
                            role = Role.RadioButton,
                            onClick = { mode = Mode.FIXED_DURATION },
                        ),
                    ) {
                        RadioButton(
                            selected = mode == Mode.FIXED_DURATION,
                            onClick = null,
                        )
                        Text(stringResource(R.string.amex_installment_count), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Spacer(Modifier.height(16.dp))
                when (mode) {
                    Mode.FIXED_AMOUNT -> OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                        label = { Text(stringResource(R.string.amex_installment_amount)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                    Mode.FIXED_DURATION -> OutlinedTextField(
                        value = durationInput,
                        onValueChange = { durationInput = it.filter { c -> c.isDigit() } },
                        label = { Text(stringResource(R.string.amex_months_count)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }
                if (counterpart.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        counterpart,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (mode) {
                        Mode.FIXED_AMOUNT -> parsedAmount?.let { onConfirm(AmexInstallmentStrategy.FixedAmount(it)) }
                        Mode.FIXED_DURATION -> parsedDuration?.let { onConfirm(AmexInstallmentStrategy.FixedDuration(it)) }
                    }
                },
                enabled = isValid,
            ) { Text(stringResource(R.string.amex_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

private enum class Mode { FIXED_AMOUNT, FIXED_DURATION }

private fun Double.toDisplayString(): String = String.format(java.util.Locale.getDefault(), "%.2f", this)

private fun Double.roundTo2(): Double = round(this * 100.0) / 100.0
