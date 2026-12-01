package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.DepositRequest
import com.example.data.model.LivePoolSummary
import com.example.data.model.UserProfile
import com.example.data.model.WithdrawalRequest
import com.example.data.util.FormatUtils
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CyanTertiary
import com.example.ui.theme.GoldSecondary
import com.example.ui.theme.SuccessGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminPanelScreen(
    deposits: List<DepositRequest>,
    withdrawals: List<WithdrawalRequest>,
    users: List<UserProfile>,
    pool: LivePoolSummary,
    isSubmitting: Boolean,
    onApproveDeposit: (DepositRequest) -> Unit,
    onRejectDeposit: (DepositRequest) -> Unit,
    onApproveWithdrawal: (WithdrawalRequest) -> Unit,
    onRejectWithdrawal: (WithdrawalRequest) -> Unit,
    onBack: () -> Unit
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val pendingDepositCount = deposits.count { it.status == "pending" }
    val pendingWithdrawCount = withdrawals.count { it.status == "pending" }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = CyanTertiary)
                        Text("Admin Control Panel")
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatMetricCard(
                    title = "Live Pool",
                    value = FormatUtils.formatInr(pool.totalPoolAmount),
                    icon = Icons.Default.Pool,
                    accentColor = CyanTertiary,
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    title = "Members",
                    value = users.size.toString(),
                    icon = Icons.Default.Group,
                    accentColor = GoldSecondary,
                    modifier = Modifier.weight(1f)
                )
            }

            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Deposits ($pendingDepositCount)") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Withdrawals ($pendingWithdrawCount)") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Users (${users.size})") }
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        if (deposits.isEmpty()) {
                            item { EmptyAdminCard("No deposit requests yet.") }
                        } else {
                            items(deposits, key = { it.id }) { req ->
                                AdminDepositCard(
                                    req = req,
                                    isSubmitting = isSubmitting,
                                    onApprove = { onApproveDeposit(req) },
                                    onReject = { onRejectDeposit(req) }
                                )
                            }
                        }
                    }
                    1 -> {
                        if (withdrawals.isEmpty()) {
                            item { EmptyAdminCard("No withdrawal requests yet.") }
                        } else {
                            items(withdrawals, key = { it.id }) { req ->
                                AdminWithdrawalCard(
                                    req = req,
                                    isSubmitting = isSubmitting,
                                    onApprove = { onApproveWithdrawal(req) },
                                    onReject = { onRejectWithdrawal(req) }
                                )
                            }
                        }
                    }
                    else -> {
                        if (users.isEmpty()) {
                            item { EmptyAdminCard("No registered users yet.") }
                        } else {
                            items(users, key = { it.id }) { user ->
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(user.displayName, style = MaterialTheme.typography.titleSmall)
                                            Text("+91 ${user.mobileNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            Text("Ref: ${user.referralCode} • Earned: ${FormatUtils.formatInr(user.referralEarnings)}", style = MaterialTheme.typography.labelSmall, color = GoldSecondary)
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(FormatUtils.formatInr(user.balance), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                            Text("Dep: ${FormatUtils.formatInr(user.totalDeposited)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyAdminCard(message: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(20.dp)
        )
    }
}

@Composable
private fun AdminDepositCard(
    req: DepositRequest,
    isSubmitting: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(req.userName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("+91 ${req.mobileNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusBadge(req.status)
            }
            Text(
                text = "Deposit ${FormatUtils.formatInr(req.amount)} + 8% (${FormatUtils.formatInr(req.commission)}) = ${FormatUtils.formatInr(req.totalCredit)}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "UTR: ${req.utrNumber} • UPI: ${req.upiId}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (req.status == "pending") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onApprove,
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = MaterialTheme.colorScheme.onPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_approve_deposit_${req.id}")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Approve & Credit")
                    }
                    OutlinedButton(
                        onClick = onReject,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_reject_deposit_${req.id}")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reject")
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminWithdrawalCard(
    req: WithdrawalRequest,
    isSubmitting: Boolean,
    onApprove: () -> Unit,
    onReject: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(req.userName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("+91 ${req.mobileNumber}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                StatusBadge(req.status)
            }
            Text(
                text = "Withdraw ${FormatUtils.formatInr(req.amount)}",
                style = MaterialTheme.typography.titleMedium,
                color = GoldSecondary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Payout To: ${req.payoutDestination}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (req.status == "pending") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onApprove,
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = MaterialTheme.colorScheme.onPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_approve_withdrawal_${req.id}")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Approve Payout")
                    }
                    OutlinedButton(
                        onClick = onReject,
                        enabled = !isSubmitting,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("admin_reject_withdrawal_${req.id}")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reject")
                    }
                }
            }
        }
    }
}
