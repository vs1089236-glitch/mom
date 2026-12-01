package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

object SuperDayConstants {
    const val APP_NAME = "SuperDay"
    const val OFFICIAL_UPI_ID = "vishalkumar90@upi"
    const val OFFICIAL_PAYEE_NAME = "Vishal Kumar"
    const val MIN_DEPOSIT_INR = 10_000L
    const val MAX_DEPOSIT_INR = 100_000L
    const val COMMISSION_RATE_PERCENT = 8L
    const val MIN_WITHDRAWAL_INR = 1_000L
    const val MAX_WITHDRAWAL_INR = 100_000L
    const val REFERRAL_BONUS_PERCENT = 5L
    const val ADMIN_EMAIL = "vs1089236@gmail.com"
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val mobileNumber: String = "",
    val passwordHash: String = "",
    val passwordSalt: String = "",
    val balance: Long = 0L,
    val totalDeposited: Long = 0L,
    val totalCommission: Long = 0L,
    val totalWithdrawn: Long = 0L,
    val referralCode: String = "",
    val referredByCode: String? = null,
    val referralEarnings: Long = 0L,
    val referralCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WalletTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "deposit", // deposit | commission | withdrawal | referral
    val amount: Long = 0L,
    val commissionAmount: Long = 0L,
    val status: String = "pending", // pending | approved | rejected
    val referenceCode: String = "",
    val note: String = "",
    val otpVerified: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DepositRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mobileNumber: String = "",
    val userName: String = "",
    val amount: Long = 0L,
    val commission: Long = 0L,
    val totalCredit: Long = 0L,
    val upiId: String = SuperDayConstants.OFFICIAL_UPI_ID,
    val utrNumber: String = "",
    val otpVerified: Boolean = false,
    val status: String = "pending", // pending | approved | rejected
    val userTxId: String = "",
    val adminNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class WithdrawalRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val mobileNumber: String = "",
    val userName: String = "",
    val amount: Long = 0L,
    val payoutDestination: String = "",
    val otpVerified: Boolean = false,
    val status: String = "pending", // pending | approved | rejected
    val userTxId: String = "",
    val adminNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LivePoolSummary(
    @DocumentId val id: String = "",
    val poolName: String = "SuperDay Growth Pool",
    val totalPoolAmount: Long = 0L,
    val totalCommissionPaid: Long = 0L,
    val activeContributors: Long = 0L,
    val commissionRatePercent: Long = SuperDayConstants.COMMISSION_RATE_PERCENT,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LiveFeedItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val maskedPhone: String = "",
    val eventType: String = "deposit_pending",
    val amount: Long = 0L,
    val commission: Long = 0L,
    val label: String = "",
    val visibility: String = "public",
    @ServerTimestamp val createdAt: Timestamp? = null
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
