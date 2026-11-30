package com.expense.management.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.expense.management.R
import com.expense.management.data.CreditCardInstallmentPlanEntity
import com.expense.management.data.InstallmentScheduledPaymentEntity
import com.expense.management.domain.model.ActiveCreditCard
import com.expense.management.domain.model.CreditCardSummary
import com.expense.management.domain.model.CreditCardType
import com.expense.management.domain.model.CycleCharge
import com.expense.management.domain.model.InstallmentStatus
import com.expense.management.ui.format.formatMoney
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Una pagina del pager carte della dashboard: la card, l'avviso "piano da aggiornare" e le rate future, impilati.
 * Stateless: i dialoghi restano nella dashboard, qui arrivano solo dati e callback.
 */
@Composable
fun CreditCardPage(
    card: ActiveCreditCard,
    summary: CreditCardSummary?,
    plans: List<CreditCardInstallmentPlanEntity>,
    scheduledByPlan: Map<String, List<InstallmentScheduledPaymentEntity>>,
    currencySymbol: String,
    isAmountHidden: Boolean,
    locale: Locale,
    onPayRevolving: (ActiveCreditCard) -> Unit,
    onPayInstallment: (ActiveCreditCard, CreditCardInstallmentPlanEntity) -> Unit,
    onEditPlan: (ActiveCreditCard, CreditCardInstallmentPlanEntity) -> Unit,
    onSetupPlan: (ActiveCreditCard) -> Unit,
    onOpenStatement: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val nextPlan = plans.filter { it.paidCount < it.installmentCount }.minByOrNull { it.startDate }
    val totalUtilized = summary?.totalUtilized ?: 0.0
    val payAction: (() -> Unit)? = when (card.cardType) {
        CreditCardType.REVOLVING -> {
            { onPayRevolving(card) }
        }
        CreditCardType.INSTALLMENT -> nextPlan?.let { plan -> { onPayInstallment(card, plan) } }
        else -> null
    }
    val setupAction: (() -> Unit)? = when (card.cardType) {
        CreditCardType.INSTALLMENT -> if (nextPlan != null) {
            { onEditPlan(card, nextPlan) }
        } else {
            { onSetupPlan(card) }
        }
        else -> null
    }
    // Card, avviso e rate future impilati: senza Column il pager li sovrappone
    Column(modifier) {
        CreditCardItem(
            name = card.name,
            limit = card.limit,
            spent = summary?.displayedSpent ?: 0.0,
            progress = summary?.progress ?: 0f,
            currencySymbol = currencySymbol,
            isAmountHidden = isAmountHidden,
            type = card.cardType,
            totalUtilized = totalUtilized,
            totalPaid = summary?.totalPaid ?: 0.0,
            locale = locale,
            totalRepaid = summary?.totalRepaid ?: 0.0,
            installmentInfo = if (card.cardType == CreditCardType.INSTALLMENT && plans.isNotEmpty()) {
                stringResource(R.string.installments_paid_progress, plans.sumOf { it.paidCount }, plans.sumOf { it.installmentCount })
            } else {
                null
            },
            onPayInstallment = payAction,
            onSetupPlan = setupAction,
            // Solo le carte a saldo e Amex con un ciclo configurato hanno un estratto
            onClick = if (card.settlesThroughCycles) {
                { onOpenStatement(card.id) }
            } else {
                null
            },
            availableCredit = summary?.availableCredit,
            nextCharge = summary?.nextCharge,
        )
        if (card.cardType == CreditCardType.INSTALLMENT && nextPlan != null) {
            if (totalUtilized > nextPlan.totalAmount) {
                PlanNeedsUpdateBanner(onUpdate = { onEditPlan(card, nextPlan) })
            }
            val pendingPayments = scheduledByPlan[nextPlan.id].orEmpty().filter { it.status == InstallmentStatus.PENDING }
            if (pendingPayments.isNotEmpty()) {
                UpcomingInstallmentsCard(pendingPayments, currencySymbol, isAmountHidden, locale)
            }
        }
    }
}

/** Acquisti nuovi sulla carta oltre il piano: invito ad aggiornarlo. */
@Composable
private fun PlanNeedsUpdateBanner(onUpdate: () -> Unit) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Warning, null, tint = MaterialTheme.colorScheme.onErrorContainer, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.plan_new_purchases_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    stringResource(R.string.plan_new_purchases_message),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                )
            }
            OutlinedButton(onClick = onUpdate) { Text(stringResource(R.string.update_action)) }
        }
    }
}

/** Rate mostrate prima di "altre N": la pagina resta bassa anche con un piano lungo. */
internal const val UPCOMING_INSTALLMENTS_PREVIEW = 3

/** Rate ancora da pagare del piano, con data e importo: le prime [UPCOMING_INSTALLMENTS_PREVIEW], le altre a richiesta. */
@Composable
private fun UpcomingInstallmentsCard(
    payments: List<InstallmentScheduledPaymentEntity>,
    currencySymbol: String,
    isAmountHidden: Boolean,
    locale: Locale,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val hiddenCount = payments.size - UPCOMING_INSTALLMENTS_PREVIEW
    val shown = if (expanded || hiddenCount <= 0) payments else payments.take(UPCOMING_INSTALLMENTS_PREVIEW)
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp).animateContentSize(),
    ) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = if (hiddenCount > 0) 0.dp else 12.dp)) {
            Text(stringResource(R.string.upcoming_installments), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            shown.forEach { payment ->
                Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    val dueDate = runCatching { LocalDate.parse(payment.dueDate, DateTimeFormatter.ISO_LOCAL_DATE) }.getOrNull()
                    Text(
                        dueDate?.format(DateTimeFormatter.ofPattern("dd/MM/yyyy", locale)) ?: payment.dueDate,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        formatMoney(payment.amount, currencySymbol, locale, isAmountHidden),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            if (hiddenCount > 0) {
                TextButton(onClick = { expanded = !expanded }, modifier = Modifier.align(Alignment.End)) {
                    Text(
                        if (expanded) {
                            stringResource(R.string.upcoming_installments_less)
                        } else {
                            pluralStringResource(R.plurals.upcoming_installments_more, hiddenCount, hiddenCount)
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun CreditCardItem(
    modifier: Modifier = Modifier,
    name: String,
    limit: Double,
    spent: Double,
    progress: Float,
    currencySymbol: String,
    isAmountHidden: Boolean,
    type: CreditCardType,
    totalUtilized: Double = 0.0,
    totalPaid: Double = 0.0,
    totalRepaid: Double = 0.0,
    installmentInfo: String? = null,
    locale: Locale = Locale.getDefault(),
    onPayInstallment: (() -> Unit)? = null,
    onSetupPlan: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    availableCredit: Double? = null,
    nextCharge: CycleCharge? = null,
) {
    val formatAmount = { amount: Double ->
        formatMoney(amount, currencySymbol, locale, isAmountHidden)
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.CreditCard, stringResource(R.string.credit_card), tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    if (type == CreditCardType.REVOLVING || type == CreditCardType.INSTALLMENT || type == CreditCardType.AMEX_HYBRID) {
                        Text(
                            when (type) {
                                CreditCardType.INSTALLMENT -> if (installmentInfo != null) installmentInfo else stringResource(R.string.installment_plan)
                                CreditCardType.AMEX_HYBRID -> stringResource(R.string.amex_hybrid_label)
                                else -> stringResource(R.string.installment_plan)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (progress > 0.9f) {
                    Spacer(modifier = Modifier.weight(1f))
                    Icon(
                        Icons.Default.Warning,
                        contentDescription = stringResource(R.string.limit_warning),
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(16.dp))

            // Con il ciclo (availableCredit) la carta mostra prossimo addebito e disponibile, non utilizzato/rimborsato
            if (availableCredit == null && (type == CreditCardType.REVOLVING || type == CreditCardType.INSTALLMENT || type == CreditCardType.AMEX_HYBRID)) {
                Text(
                    text = stringResource(R.string.revolving_utilized_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatMoney(totalUtilized, currencySymbol, locale, isAmountHidden),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.revolving_paid_label),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatMoney(totalRepaid, currencySymbol, locale, isAmountHidden),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.secondary,
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            val limitUsedDescription = stringResource(R.string.limit_used_desc, (progress * 100).toInt())
            LinearProgressIndicator(
                progress = { progress.coerceAtMost(1f) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .semantics { contentDescription = limitUsedDescription },
                color = if (progress > 0.8f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Spacer(modifier = Modifier.height(16.dp))
            if (availableCredit != null) {
                // Carta a saldo con ciclo: prossimo addebito sul conto e plafond ancora disponibile, uno sotto l'altro
                // (affiancati, con importi lunghi o schermi stretti il disponibile finiva spezzato lettera per lettera)
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = nextCharge?.let {
                            stringResource(R.string.card_next_charge, it.dueDate.format(DateTimeFormatter.ofPattern("dd/MM")), formatAmount(it.amount))
                        } ?: stringResource(R.string.card_no_next_charge),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        stringResource(R.string.card_available, formatAmount(availableCredit)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val remainingLabel = if (type == CreditCardType.REVOLVING || type == CreditCardType.AMEX_HYBRID) {
                        stringResource(R.string.revolving_remaining_label)
                    } else {
                        stringResource(R.string.spent_label)
                    }
                    Text(
                        text = "$remainingLabel ${formatMoney(spent, currencySymbol, locale, isAmountHidden)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        "${stringResource(R.string.limit_label)} ${formatMoney(limit, currencySymbol, locale)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (onPayInstallment != null || onSetupPlan != null) {
                Spacer(modifier = Modifier.height(12.dp))
                if (onPayInstallment != null) {
                    Button(
                        onClick = onPayInstallment,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Default.Payment, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.pay_installment))
                    }
                }
                if (onSetupPlan != null) {
                    OutlinedButton(
                        onClick = onSetupPlan,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(R.string.setup_installment_plan))
                    }
                }
            }
        }
    }
}
