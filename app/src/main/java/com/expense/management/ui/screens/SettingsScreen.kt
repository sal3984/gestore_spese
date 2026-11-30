package com.expense.management.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.expense.management.R
import com.expense.management.data.CurrencyRate
import com.expense.management.data.PaymentMethodEntity
import com.expense.management.domain.model.DashboardWidget
import com.expense.management.ui.screens.settings.AboutSettingsScreen
import com.expense.management.ui.screens.settings.DisplaySettingsScreen
import com.expense.management.ui.screens.settings.GeneralSettingsScreen
import com.expense.management.ui.screens.settings.PaymentSettingsScreen
import com.expense.management.ui.screens.settings.ThemeSettingsScreen
import com.expense.management.ui.theme.AppStyle
import com.expense.management.ui.theme.AppTheme
import com.expense.management.utils.BackupUtils

/** Colonne esportabili in CSV: chiave salvata nelle preferenze -> nome mostrato. */
val EXPORT_COLUMN_MAP: Map<String, Int> = BackupUtils.EXPORT_COLUMN_LABELS

private enum class SettingsSection {
    GENERAL,
    THEME,
    PAYMENT,
    DISPLAY,
    ABOUT,
}

@Composable
fun settingsScreen(
    currentCurrency: String,
    currentDateFormat: String,
    currentThemeMode: String,
    currentAppStyle: AppStyle,
    csvExportColumns: Set<String>,
    hasTransactions: Boolean,
    currencyRates: List<CurrencyRate>,
    lastRatesUpdate: Long?,
    onRefreshCurrencyRates: () -> Unit,
    onForceCurrencyRatesUpdate: suspend () -> Unit,
    onCurrencyChange: (String) -> Unit,
    onDateFormatChange: (String) -> Unit,
    onCsvExportColumnsChange: (Set<String>) -> Unit,
    onThemeModeChange: (String) -> Unit,
    onAppStyleChange: (AppStyle) -> Unit,
    onNavigateToDataManagement: () -> Unit,
    onNavigateToSecurity: () -> Unit,
    onNavigateToPaymentMethods: () -> Unit,
    enabledWidgets: Set<DashboardWidget>,
    onEnabledWidgetsChange: (Set<DashboardWidget>) -> Unit,
    allPaymentMethods: List<PaymentMethodEntity>,
    defaultPaymentMethodId: String,
    onDefaultPaymentMethodChange: (String) -> Unit,
) {
    var selectedSection by rememberSaveable { mutableStateOf<SettingsSection?>(null) }
    // Indietro da una sezione torna alla lista delle impostazioni, come la freccia in alto
    BackHandler(enabled = selectedSection != null) { selectedSection = null }

    if (selectedSection == null) {
        SettingsList(
            onSectionSelected = { selectedSection = it },
            onNavigateToDataManagement = onNavigateToDataManagement,
            onNavigateToSecurity = onNavigateToSecurity,
        )
    } else {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                settingsSectionHeader(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    IconButton(onClick = { selectedSection = null }) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                    Text(
                        text = sectionTitle(selectedSection!!),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                HorizontalDivider()

                when (selectedSection!!) {
                    SettingsSection.GENERAL -> GeneralSettingsScreen(
                        currentCurrency = currentCurrency,
                        currentDateFormat = currentDateFormat,
                        hasTransactions = hasTransactions,
                        currencyRates = currencyRates,
                        lastRatesUpdate = lastRatesUpdate,
                        onCurrencyChange = onCurrencyChange,
                        onDateFormatChange = onDateFormatChange,
                        onRefreshCurrencyRates = onRefreshCurrencyRates,
                        onForceCurrencyRatesUpdate = onForceCurrencyRatesUpdate,
                    )
                    SettingsSection.THEME -> ThemeSettingsScreen(
                        currentThemeMode = currentThemeMode,
                        currentAppStyle = currentAppStyle,
                        onThemeModeChange = onThemeModeChange,
                        onAppStyleChange = onAppStyleChange,
                    )
                    SettingsSection.PAYMENT -> PaymentSettingsScreen(
                        allPaymentMethods = allPaymentMethods,
                        defaultPaymentMethodId = defaultPaymentMethodId,
                        onDefaultPaymentMethodChange = onDefaultPaymentMethodChange,
                        onNavigateToPaymentMethods = onNavigateToPaymentMethods,
                    )
                    SettingsSection.DISPLAY -> DisplaySettingsScreen(
                        enabledWidgets = enabledWidgets,
                        csvExportColumns = csvExportColumns,
                        onEnabledWidgetsChange = onEnabledWidgetsChange,
                        onCsvExportColumnsChange = onCsvExportColumnsChange,
                    )
                    SettingsSection.ABOUT -> AboutSettingsScreen()
                }
            }
        }
    }
}

@Composable
private fun settingsSectionHeader(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.Row(
        modifier = modifier,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        content()
    }
}

@Composable
private fun SettingsList(
    onSectionSelected: (SettingsSection) -> Unit,
    onNavigateToDataManagement: () -> Unit,
    onNavigateToSecurity: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
    ) {
        SettingsGroup {
            SettingsNavItem(
                title = stringResource(R.string.general),
                subtitle = stringResource(R.string.settings_general_subtitle),
                icon = Icons.Default.Tune,
                onClick = { onSectionSelected(SettingsSection.GENERAL) },
            )
            SettingsDivider()
            SettingsNavItem(
                title = stringResource(R.string.theme),
                subtitle = stringResource(R.string.settings_theme_subtitle),
                icon = Icons.Default.Palette,
                onClick = { onSectionSelected(SettingsSection.THEME) },
            )
            SettingsDivider()
            SettingsNavItem(
                title = stringResource(R.string.payment_methods),
                subtitle = stringResource(R.string.settings_payment_subtitle),
                icon = Icons.Default.CreditCard,
                onClick = { onSectionSelected(SettingsSection.PAYMENT) },
            )
            SettingsDivider()
            SettingsNavItem(
                title = stringResource(R.string.display_widgets_csv),
                subtitle = stringResource(R.string.settings_display_subtitle),
                icon = Icons.Default.Dashboard,
                onClick = { onSectionSelected(SettingsSection.DISPLAY) },
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        SettingsGroup {
            SettingsNavItem(
                title = stringResource(R.string.data_management),
                subtitle = stringResource(R.string.data_management_subtitle),
                icon = Icons.Default.Backup,
                onClick = onNavigateToDataManagement,
            )
            SettingsDivider()
            SettingsNavItem(
                title = stringResource(R.string.security_usability),
                subtitle = stringResource(R.string.security_settings_desc),
                icon = Icons.Default.Security,
                onClick = onNavigateToSecurity,
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        SettingsGroup {
            SettingsNavItem(
                title = stringResource(R.string.about),
                subtitle = stringResource(R.string.settings_about_subtitle),
                icon = Icons.Default.Info,
                onClick = { onSectionSelected(SettingsSection.ABOUT) },
            )
        }

        Spacer(modifier = Modifier.height(80.dp))
    }
}

/** Gruppo di voci su una card. */
@Composable
private fun SettingsGroup(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column { content() }
    }
}

/** Divisore tra due voci: tenue e rientrato come il testo, cosi' separa senza tagliare la card. */
@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
    )
}

/**
 * Unica forma di voce delle Impostazioni: icona nel colore del tema, titolo, sottotitolo facoltativo e freccia.
 * Icona e freccia sono decorative: TalkBack legge solo i testi, una volta.
 */
@Composable
internal fun SettingsNavItem(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    subtitle: String? = null,
) {
    ListItem(
        headlineContent = {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
        },
        supportingContent = subtitle?.let {
            { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        },
        leadingContent = {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        },
        trailingContent = {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier.clickable(onClick = onClick),
    )
}

@Composable
private fun sectionTitle(section: SettingsSection): String = when (section) {
    SettingsSection.GENERAL -> stringResource(R.string.general)
    SettingsSection.THEME -> stringResource(R.string.theme)
    SettingsSection.PAYMENT -> stringResource(R.string.payment_methods)
    SettingsSection.DISPLAY -> stringResource(R.string.display)
    SettingsSection.ABOUT -> stringResource(R.string.about)
}

@Preview(showBackground = true, name = "Settings List Light")
@Composable
private fun SettingsListPreview() {
    AppTheme(appStyle = AppStyle.MATERIAL_YOU, darkTheme = false) {
        SettingsList(
            onSectionSelected = {},
            onNavigateToDataManagement = {},
            onNavigateToSecurity = {},
        )
    }
}
