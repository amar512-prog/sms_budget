package com.example.smsbudgetindia.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.smsbudgetindia.data.BudgetInsight
import com.example.smsbudgetindia.data.BudgetSummary
import com.example.smsbudgetindia.data.BudgetUiState
import com.example.smsbudgetindia.data.CategorySpend
import com.example.smsbudgetindia.data.FinancialAccountSummary
import com.example.smsbudgetindia.data.LlmModelDownloadState
import com.example.smsbudgetindia.data.MonthlyCashflow
import com.example.smsbudgetindia.data.ParsedTransaction
import com.example.smsbudgetindia.data.TransactionDirection
import com.example.smsbudgetindia.ui.theme.Coral
import com.example.smsbudgetindia.ui.theme.Ink
import com.example.smsbudgetindia.ui.theme.Mint
import com.example.smsbudgetindia.ui.theme.Saffron
import com.example.smsbudgetindia.ui.theme.SaffronDeep
import com.example.smsbudgetindia.ui.theme.Sand
import com.example.smsbudgetindia.ui.theme.Slate
import com.example.smsbudgetindia.ui.theme.Teal
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BudgetScreen(
    state: BudgetUiState,
    onImportBackup: () -> Unit,
    onRefresh: () -> Unit,
    onMonthlyIncomeChanged: (String) -> Unit,
    onAutoDownloadChanged: (Boolean) -> Unit,
    onAllowMeteredDownloadChanged: (Boolean) -> Unit,
    onDownloadModelNow: () -> Unit,
    onRequestRealtimeSmsPermissions: () -> Unit,
) {
    val hasImportedData = state.transactions.isNotEmpty()
    var showSettings by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = "SMS Budget India",
                        fontWeight = FontWeight.SemiBold,
                    )
                },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                        )
                    }
                }
            )
        },
    ) { paddingValues ->
        if (showSettings) {
            SettingsSheet(
                state = state,
                onDismiss = { showSettings = false },
                onAutoDownloadChanged = onAutoDownloadChanged,
                onAllowMeteredDownloadChanged = onAllowMeteredDownloadChanged,
                onDownloadModelNow = onDownloadModelNow,
                onRequestRealtimeSmsPermissions = onRequestRealtimeSmsPermissions,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    brush = Brush.verticalGradient(
                        colors = listOf(Sand, Color(0xFFFFE7CF)),
                    ),
                )
                .padding(paddingValues),
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    HeroCard(
                        hasImportedData = hasImportedData,
                        isLoading = state.isLoading,
                        llmEnabled = state.llmEnabled,
                        onImportBackup = onImportBackup,
                        onRefresh = onRefresh,
                    )
                }

                item {
                    IncomeInputCard(
                        value = state.monthlyIncomeInput,
                        onValueChange = onMonthlyIncomeChanged,
                    )
                }

                state.importSummaryMessage?.let { message ->
                    item {
                        MessageCard(
                            title = "Import complete",
                            body = message,
                            containerColor = Color(0xFFEAFBF1),
                        )
                    }
                }

                state.errorMessage?.let { message ->
                    item {
                        MessageCard(
                            title = "Import failed",
                            body = message,
                            containerColor = Color(0xFFFFF0ED),
                        )
                    }
                }

                item {
                    ImportGuidanceCard(
                        hasImportedData = hasImportedData,
                        transactionCount = state.transactions.size,
                        onImportBackup = onImportBackup,
                        onRefresh = onRefresh,
                        isLoading = state.isLoading,
                    )
                }

                if (!hasImportedData) {
                    item {
                        MessageCard(
                            title = "No SMS permission required",
                            body = "Export your SMS to a backup XML file and import it here. The app will analyze only the messages you choose to load.",
                            containerColor = Mint,
                        )
                    }
                }

                if (hasImportedData && !state.llmEnabled) {
                    item {
                        MessageCard(
                            title = "On-device model not installed yet",
                            body = "The app is ready for a LiteRT-LM model on Android. Use the download setting below to fetch it automatically, or place `qwen3-0.6b.litertlm` in the app model path manually.",
                            containerColor = Color(0xFFFFF6E8),
                        )
                    }
                }

                state.summary?.let { summary ->
                    item {
                        SummarySection(
                            summary = summary,
                            plannedIncome = state.monthlyIncomeInput.toDoubleOrNull(),
                        )
                    }

                    if (summary.monthlyCashflows.isNotEmpty()) {
                        item {
                            MonthlyCashflowSection(monthlyCashflows = summary.monthlyCashflows)
                        }
                    }

                    if (summary.trackedAccounts.isNotEmpty()) {
                        item {
                            AccountsSection(accounts = summary.trackedAccounts)
                        }
                    }

                    item {
                        InsightsSection(insights = summary.insights)
                    }

                    if (summary.categorySpends.isNotEmpty()) {
                        item {
                            CategorySection(
                                categories = summary.categorySpends,
                                totalExpenses = summary.monthlyExpenses,
                            )
                        }
                    }

                    if (summary.recentTransactions.isNotEmpty()) {
                        item {
                            RecentTransactionsSection(transactions = summary.recentTransactions)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCard(
    hasImportedData: Boolean,
    isLoading: Boolean,
    llmEnabled: Boolean,
    onImportBackup: () -> Unit,
    onRefresh: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        shape = RoundedCornerShape(28.dp),
    ) {
        Box(
            modifier = Modifier
                .background(
                    brush = Brush.linearGradient(
                        colors = listOf(SaffronDeep, Saffron, Color(0xFFFFD8A8)),
                    ),
                )
                .padding(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AccountBalanceWallet,
                        contentDescription = null,
                        tint = Ink,
                    )
                    Text(
                        text = "Track multiple accounts from SMS",
                        style = MaterialTheme.typography.titleLarge,
                        color = Ink,
                        fontWeight = FontWeight.Bold,
                    )
                }

                Text(
                    text = "Import an SMS backup XML and group SBI, HDFC, and other bank alerts by account. Analysis runs locally with ${if (llmEnabled) "an on-device LLM" else "heuristic fallback"} on Android.",
                    color = Ink,
                )

                Button(
                    onClick = if (hasImportedData) onRefresh else onImportBackup,
                    enabled = !isLoading,
                ) {
                    Icon(
                        imageVector = if (hasImportedData) Icons.Outlined.Refresh else Icons.Outlined.FileOpen,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = when {
                            isLoading -> if (hasImportedData) "Reprocessing data..." else "Importing backup..."
                            hasImportedData -> "Reprocess data"
                            else -> "Import backup XML"
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun IncomeInputCard(
    value: String,
    onValueChange: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.72f)),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Monthly take-home income",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Optional. This is used for budget-room guidance, while the monthly income card shows only tracked credit SMS.",
                color = Slate,
            )
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                prefix = { Text("₹") },
                label = { Text("Example: 85000") },
            )
        }
    }
}

@Composable
private fun ModelDownloadSettingsCard(
    downloadState: LlmModelDownloadState,
    llmEnabled: Boolean,
    onAutoDownloadChanged: (Boolean) -> Unit,
    onAllowMeteredDownloadChanged: (Boolean) -> Unit,
    onDownloadModelNow: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.78f)),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "On-device LLM model",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (llmEnabled) {
                            "LiteRT-LM is active for adaptive SMS parsing."
                        } else {
                            "Download the LiteRT model once and keep SMS parsing fully on-device."
                        },
                        color = Slate,
                    )
                }
                Switch(
                    checked = downloadState.autoDownloadEnabled,
                    onCheckedChange = onAutoDownloadChanged,
                )
            }

            Text(
                text = "Auto-download on unmetered internet",
                fontWeight = FontWeight.SemiBold,
                color = Ink,
            )
            Text(
                text = downloadState.statusMessage,
                color = Slate,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Allow metered network",
                        fontWeight = FontWeight.SemiBold,
                        color = Ink,
                    )
                    Text(
                        text = "Enable this if you want the model to download over mobile data too.",
                        color = Slate,
                    )
                }
                Switch(
                    checked = downloadState.allowMeteredDownload,
                    onCheckedChange = onAllowMeteredDownloadChanged,
                )
            }

            if (downloadState.isDownloading) {
                LinearProgressIndicator(
                    progress = {
                        (downloadState.progressPercent?.div(100f) ?: 0.15f).coerceIn(0f, 1f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp),
                )
            }

            if (!downloadState.modelInstalled) {
                Button(
                    onClick = onDownloadModelNow,
                    enabled = !downloadState.isDownloading,
                ) {
                    Text(
                        text = if (downloadState.isDownloading) {
                            "Download in progress"
                        } else {
                            "Download model now"
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsSheet(
    state: BudgetUiState,
    onDismiss: () -> Unit,
    onAutoDownloadChanged: (Boolean) -> Unit,
    onAllowMeteredDownloadChanged: (Boolean) -> Unit,
    onDownloadModelNow: () -> Unit,
    onRequestRealtimeSmsPermissions: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                RealtimeSmsSettingsCard(
                    realtimeSmsAvailable = state.realtimeSmsAvailable,
                    smsPermissionsGranted = state.smsPermissionsGranted,
                    onRequestRealtimeSmsPermissions = onRequestRealtimeSmsPermissions,
                )
            }

            item {
                ModelDownloadSettingsCard(
                    downloadState = state.llmModelDownloadState,
                    llmEnabled = state.llmEnabled,
                    onAutoDownloadChanged = onAutoDownloadChanged,
                    onAllowMeteredDownloadChanged = onAllowMeteredDownloadChanged,
                    onDownloadModelNow = onDownloadModelNow,
                )
            }
        }
    }
}

@Composable
private fun RealtimeSmsSettingsCard(
    realtimeSmsAvailable: Boolean,
    smsPermissionsGranted: Boolean,
    onRequestRealtimeSmsPermissions: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.78f)),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Live SMS monitoring",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = when {
                    realtimeSmsAvailable && smsPermissionsGranted ->
                        "Realtime monitoring is active in this build. New bank alerts can be parsed as they arrive."
                    realtimeSmsAvailable ->
                        "This internal build includes a BroadcastReceiver for new SMS alerts. Grant permissions here if you want live monitoring in addition to backup import."
                    else ->
                        "This install is the import-safe flavor. Build the `realtimeSms` variant when you want BroadcastReceiver-based testing."
                },
                color = Slate,
            )

            if (realtimeSmsAvailable) {
                Button(
                    onClick = onRequestRealtimeSmsPermissions,
                    enabled = !smsPermissionsGranted,
                ) {
                    Text(
                        text = if (smsPermissionsGranted) {
                            "SMS permissions granted"
                        } else {
                            "Grant SMS permissions"
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportGuidanceCard(
    hasImportedData: Boolean,
    transactionCount: Int,
    onImportBackup: () -> Unit,
    onRefresh: () -> Unit,
    isLoading: Boolean,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.78f)),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Backup import",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (hasImportedData) {
                    "Loaded $transactionCount detected transactions from imported SMS backup data. Import another XML file to merge more messages, or reprocess the current data after model changes."
                } else {
                    "Choose an SMS backup XML file from apps like SMS Backup & Restore. The app reads only the file you select and never requests inbox access."
                },
                color = Slate,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onImportBackup,
                    enabled = !isLoading,
                ) {
                    Text(if (hasImportedData) "Import another XML" else "Choose XML file")
                }
                if (hasImportedData) {
                    Button(
                        onClick = onRefresh,
                        enabled = !isLoading,
                    ) {
                        Text("Reprocess")
                    }
                }
            }
        }
    }
}

@Composable
private fun SummarySection(
    summary: BudgetSummary,
    plannedIncome: Double?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "${summary.monthLabel} overall",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetricCard(
                modifier = Modifier.weight(1f),
                label = "Expenses",
                value = formatInr(summary.monthlyExpenses),
                tint = Coral,
                icon = Icons.Outlined.ArrowUpward,
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                label = "Income",
                value = formatInr(summary.monthlyIncome),
                tint = Teal,
                icon = Icons.Outlined.ArrowDownward,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MetricCard(
                modifier = Modifier.weight(1f),
                label = "Budget room",
                value = formatInr(summary.savingsRoom),
                tint = SaffronDeep,
                icon = Icons.Outlined.Insights,
            )
            MetricCard(
                modifier = Modifier.weight(1f),
                label = "Accounts",
                value = summary.trackedAccounts.size.toString(),
                tint = Ink,
                icon = Icons.Outlined.AutoAwesome,
            )
        }

        if (plannedIncome != null && plannedIncome > 0.0) {
            MessageCard(
                title = "Planned income is guiding the budget-room card",
                body = "Tracked credit SMS this month add up to ${formatInr(summary.monthlyIncome)}, while your planned income is ${formatInr(plannedIncome)}.",
                containerColor = Color.White.copy(alpha = 0.72f),
            )
        }
    }
}

@Composable
private fun MetricCard(
    modifier: Modifier = Modifier,
    label: String,
    value: String,
    tint: Color,
    icon: ImageVector,
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.76f)),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
            )
            Text(
                text = label,
                color = Slate,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Ink,
            )
        }
    }
}

@Composable
private fun MonthlyCashflowSection(
    monthlyCashflows: List<MonthlyCashflow>,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.82f)),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Monthly income vs expenses",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Drag horizontally to compare past months.",
                color = Slate,
            )

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(end = 6.dp),
            ) {
                items(monthlyCashflows, key = { it.monthKey }) { cashflow ->
                    MonthlyCashflowCard(cashflow = cashflow)
                }
            }
        }
    }
}

@Composable
private fun MonthlyCashflowCard(
    cashflow: MonthlyCashflow,
) {
    Card(
        modifier = Modifier.width(248.dp),
        colors = CardDefaults.cardColors(containerColor = Mint.copy(alpha = 0.36f)),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = cashflow.monthLabel,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Net ${formatSignedInr(cashflow.income - cashflow.expenses)}",
                color = Slate,
            )
            Text(
                text = "+ ${formatInr(cashflow.income)}",
                color = Teal,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "- ${formatInr(cashflow.expenses)}",
                color = Coral,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun AccountsSection(
    accounts: List<FinancialAccountSummary>,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.82f)),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Accounts tracked this month",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            accounts.forEach { account ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Mint.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = account.accountDisplayName,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${account.transactionCount} tracked SMS alerts",
                            color = Slate,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Income ${formatInr(account.income)}",
                                color = Teal,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Expenses ${formatInr(account.expenses)}",
                                color = Coral,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightsSection(insights: List<BudgetInsight>) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Budget insights",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )

        insights.forEach { insight ->
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.8f)),
                shape = RoundedCornerShape(22.dp),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = insight.title,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = insight.description,
                        color = Slate,
                    )
                }
            }
        }
    }
}

@Composable
private fun CategorySection(
    categories: List<CategorySpend>,
    totalExpenses: Double,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.82f)),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = "Where the money is going",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            categories.forEach { category ->
                val progress = if (totalExpenses <= 0.0) 0f else (category.amount / totalExpenses).toFloat()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(text = category.category.label)
                        Text(
                            text = formatInr(category.amount),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    LinearProgressIndicator(
                        progress = { progress.coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun RecentTransactionsSection(
    transactions: List<ParsedTransaction>,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.82f)),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Recent transactions",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )

            transactions.forEach { transaction ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = transaction.merchant ?: transaction.accountDisplayName,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${transaction.accountDisplayName} • ${transaction.category.label} • ${formatDate(transaction.occurredAtMillis)}",
                            color = Slate,
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = buildString {
                            append(if (transaction.direction == TransactionDirection.DEBIT) "- " else "+ ")
                            append(formatInr(transaction.amount))
                        },
                        color = if (transaction.direction == TransactionDirection.DEBIT) Coral else Teal,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun MessageCard(
    title: String,
    body: String,
    containerColor: Color,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = body,
                color = Slate,
            )
        }
    }
}

private fun formatInr(amount: Double): String {
    return NumberFormat.getCurrencyInstance(Locale("en", "IN")).format(amount)
}

private fun formatSignedInr(amount: Double): String {
    val prefix = if (amount >= 0) "+" else "-"
    return "$prefix ${formatInr(kotlin.math.abs(amount))}"
}

private fun formatDate(timestampMillis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH)
    return Instant.ofEpochMilli(timestampMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .format(formatter)
}
