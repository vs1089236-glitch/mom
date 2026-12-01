package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.UserProfile
import com.example.data.util.FormatUtils
import com.example.ui.theme.CyanTertiary
import com.example.ui.theme.GoldSecondary

@Composable
fun MenuScreen(
    profile: UserProfile,
    isAdmin: Boolean,
    onOpenDeposit: () -> Unit,
    onOpenWithdraw: () -> Unit,
    onOpenProfileHistory: () -> Unit,
    onOpenReferral: () -> Unit,
    onOpenAdminPanel: () -> Unit,
    onLockMobileSession: () -> Unit,
    onSignOutGoogle: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Account Summary Header
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenProfileHistory() }
                    .testTag("menu_account_card")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Account",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                        Column {
                            Text(
                                text = profile.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "+91 ${profile.mobileNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "Balance: ${FormatUtils.formatInr(profile.balance)}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Open Profile")
                }
            }
        }

        item {
            Text(
                text = "Account & Services",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        item {
            MenuActionCard(
                icon = Icons.Default.AddCircle,
                title = "Deposit via UPI / QR (8% Commission)",
                subtitle = "Min ₹10,000 – Max ₹1,00,000 • vishalkumar90@upi",
                accent = MaterialTheme.colorScheme.primary,
                testTag = "menu_deposit_item",
                onClick = onOpenDeposit
            )
        }

        item {
            MenuActionCard(
                icon = Icons.Default.Payments,
                title = "Withdraw Funds",
                subtitle = "Min ₹1,000 – Max ₹1,00,000 • OTP Verified",
                accent = MaterialTheme.colorScheme.primary,
                testTag = "menu_withdraw_item",
                onClick = onOpenWithdraw
            )
        }

        item {
            MenuActionCard(
                icon = Icons.Default.History,
                title = "Profile & Transaction History",
                subtitle = "View wallet balance, deposits, commissions & payouts",
                accent = CyanTertiary,
                testTag = "menu_profile_history_item",
                onClick = onOpenProfileHistory
            )
        }

        item {
            MenuActionCard(
                icon = Icons.Default.CardGiftcard,
                title = "Refer & Earn (Total: ${FormatUtils.formatInr(profile.referralEarnings)})",
                subtitle = "Code: ${profile.referralCode} • 5% bonus on referral deposits",
                accent = GoldSecondary,
                testTag = "menu_referral_item",
                onClick = onOpenReferral
            )
        }

        if (isAdmin) {
            item {
                MenuActionCard(
                    icon = Icons.Default.AdminPanelSettings,
                    title = "Admin Approval Panel",
                    subtitle = "Approve/Reject deposits, withdrawals & manage live pool",
                    accent = CyanTertiary,
                    testTag = "menu_admin_panel_item",
                    onClick = onOpenAdminPanel
                )
            }
        }

        item {
            Text(
                text = "Security & Session",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp)
            )
        }

        item {
            MenuActionCard(
                icon = Icons.Default.Lock,
                title = "Lock Mobile Session",
                subtitle = "Return to Mobile Number & Password screen",
                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                testTag = "menu_lock_session_item",
                onClick = onLockMobileSession
            )
        }

        item {
            MenuActionCard(
                icon = Icons.AutoMirrored.Filled.ExitToApp,
                title = "Sign Out",
                subtitle = "Sign out of ${profile.email}",
                accent = MaterialTheme.colorScheme.error,
                testTag = "menu_sign_out_item",
                onClick = onSignOutGoogle
            )
        }
    }
}

@Composable
private fun MenuActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    color = accent.copy(alpha = 0.14f),
                    shape = CircleShape,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, contentDescription = title, tint = accent, modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
