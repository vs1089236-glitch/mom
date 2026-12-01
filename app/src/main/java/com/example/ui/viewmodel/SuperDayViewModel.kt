package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.DepositRequest
import com.example.data.model.LiveFeedItem
import com.example.data.model.LivePoolSummary
import com.example.data.model.SuperDayConstants
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.data.repository.SuperDayRepository
import com.example.data.util.FormatUtils
import com.example.data.util.SecurityUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface PendingOtpAction {
    data class Deposit(val amount: Long, val utrNumber: String) : PendingOtpAction
    data class Withdrawal(val amount: Long, val payoutDestination: String) : PendingOtpAction
    data class PasswordReset(val newMobile: String?, val newPassword: String) : PendingOtpAction
}

data class OtpChallenge(
    val code: String,
    val purposeLabel: String,
    val maskedPhone: String,
    val expiresAtMillis: Long,
    val attemptsLeft: Int = 3,
    val pendingAction: PendingOtpAction,
    val errorText: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class SuperDayViewModel(
    private val repository: SuperDayRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _isAdmin = MutableStateFlow(false)
    val isAdmin: StateFlow<Boolean> = _isAdmin.asStateFlow()

    private val _isMobileUnlocked = MutableStateFlow(false)
    val isMobileUnlocked: StateFlow<Boolean> = _isMobileUnlocked.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _otpChallenge = MutableStateFlow<OtpChallenge?>(null)
    val otpChallenge: StateFlow<OtpChallenge?> = _otpChallenge.asStateFlow()

    init {
        viewModelScope.launch {
            _isAdmin.value = repository.checkIsAdmin(currentUserId)
        }
    }

    val userProfileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .toUiStateFlow("Failed to load profile")

    val transactionsState: StateFlow<UiState<List<WalletTransaction>>> = repository.observeTransactions(currentUserId)
        .toUiStateFlow("Failed to load transactions")

    val userDepositsState: StateFlow<UiState<List<DepositRequest>>> = repository.observeUserDeposits(currentUserId)
        .toUiStateFlow("Failed to load deposit requests")

    val userWithdrawalsState: StateFlow<UiState<List<WithdrawalRequest>>> = repository.observeUserWithdrawals(currentUserId)
        .toUiStateFlow("Failed to load withdrawal requests")

    val livePoolState: StateFlow<UiState<LivePoolSummary>> = repository.observeLivePool()
        .toUiStateFlow("Failed to load live pool")

    val liveFeedState: StateFlow<UiState<List<LiveFeedItem>>> = repository.observeLiveFeed()
        .toUiStateFlow("Failed to load live feed")

    val adminDepositsState: StateFlow<UiState<List<DepositRequest>>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin) repository.observeAllDeposits() else flowOf(emptyList())
        }
        .toUiStateFlow("Failed to load admin deposits")

    val adminWithdrawalsState: StateFlow<UiState<List<WithdrawalRequest>>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin) repository.observeAllWithdrawals() else flowOf(emptyList())
        }
        .toUiStateFlow("Failed to load admin withdrawals")

    val adminUsersState: StateFlow<UiState<List<UserProfile>>> = _isAdmin
        .flatMapLatest { admin ->
            if (admin) repository.observeAllUsers() else flowOf(emptyList())
        }
        .toUiStateFlow("Failed to load admin users")

    private fun <T> Flow<T>.toUiStateFlow(fallbackError: String): StateFlow<UiState<T>> {
        return this
            .map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackError, rootError)
                emit(UiState.Error(rootError.localizedMessage ?: fallbackError))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun clearAuthError() {
        _authError.value = null
    }

    fun lockMobileSession() {
        _isMobileUnlocked.value = false
        _authError.value = null
    }

    fun loginWithMobileAndPassword(
        profile: UserProfile,
        mobileInput: String,
        passwordInput: String
    ) {
        val cleanMobile = mobileInput.filter { it.isDigit() }
        if (!SecurityUtils.isValidIndianMobile(cleanMobile)) {
            _authError.value = "Enter a valid 10-digit mobile number"
            return
        }
        if (cleanMobile != profile.mobileNumber) {
            _authError.value = "Mobile number does not match registered SuperDay account (${SecurityUtils.maskMobile(profile.mobileNumber)})"
            return
        }
        if (passwordInput.length < 6) {
            _authError.value = "Enter your 6+ character password"
            return
        }
        val valid = SecurityUtils.verifyPassword(passwordInput, profile.passwordSalt, profile.passwordHash)
        if (!valid) {
            _authError.value = "Incorrect password. Try again or reset via OTP."
            return
        }
        _authError.value = null
        _isMobileUnlocked.value = true
    }

    fun registerMobileAccount(
        displayName: String,
        mobileInput: String,
        passwordInput: String,
        referredByCode: String?
    ) {
        val cleanMobile = mobileInput.filter { it.isDigit() }
        if (!SecurityUtils.isValidIndianMobile(cleanMobile)) {
            _authError.value = "Enter a valid 10-digit mobile number"
            return
        }
        if (passwordInput.length < 6) {
            _authError.value = "Password must be at least 6 characters"
            return
        }
        viewModelScope.launch {
            _isSubmitting.value = true
            _authError.value = null
            val res = repository.registerMobileAccount(displayName, cleanMobile, passwordInput, referredByCode)
            _isSubmitting.value = false
            res.onSuccess {
                _isMobileUnlocked.value = true
                _bannerMessage.value = "SuperDay mobile account created!"
            }.onFailure { err ->
                _authError.value = err.localizedMessage ?: "Registration failed"
            }
        }
    }

    fun startDepositOtp(profile: UserProfile, amount: Long, utrNumber: String) {
        if (amount !in SuperDayConstants.MIN_DEPOSIT_INR..SuperDayConstants.MAX_DEPOSIT_INR) {
            _bannerMessage.value = "Deposit must be between ${FormatUtils.formatInr(SuperDayConstants.MIN_DEPOSIT_INR)} and ${FormatUtils.formatInr(SuperDayConstants.MAX_DEPOSIT_INR)}"
            return
        }
        val cleanUtr = utrNumber.trim()
        if (cleanUtr.length < 6) {
            _bannerMessage.value = "Enter valid UTR / UPI reference (min 6 characters)"
            return
        }
        val commission = (amount * SuperDayConstants.COMMISSION_RATE_PERCENT) / 100L
        issueOtp(
            mobile = profile.mobileNumber,
            purpose = "Confirm Deposit ${FormatUtils.formatInr(amount)} (+${FormatUtils.formatInr(commission)} 8% Comm.)",
            action = PendingOtpAction.Deposit(amount, cleanUtr)
        )
    }

    fun startWithdrawalOtp(profile: UserProfile, amount: Long, payoutDestination: String) {
        if (amount !in SuperDayConstants.MIN_WITHDRAWAL_INR..SuperDayConstants.MAX_WITHDRAWAL_INR) {
            _bannerMessage.value = "Withdrawal must be between ${FormatUtils.formatInr(SuperDayConstants.MIN_WITHDRAWAL_INR)} and ${FormatUtils.formatInr(SuperDayConstants.MAX_WITHDRAWAL_INR)}"
            return
        }
        if (amount > profile.balance) {
            _bannerMessage.value = "Insufficient balance (${FormatUtils.formatInr(profile.balance)})"
            return
        }
        if (payoutDestination.trim().length < 4) {
            _bannerMessage.value = "Enter your UPI ID or Bank Account + IFSC"
            return
        }
        issueOtp(
            mobile = profile.mobileNumber,
            purpose = "Authorize Withdrawal of ${FormatUtils.formatInr(amount)}",
            action = PendingOtpAction.Withdrawal(amount, payoutDestination.trim())
        )
    }

    fun startPasswordResetOtp(profile: UserProfile, newMobile: String?, newPassword: String) {
        if (newPassword.length < 6) {
            _authError.value = "New password must be at least 6 characters"
            return
        }
        if (!newMobile.isNullOrBlank() && !SecurityUtils.isValidIndianMobile(newMobile.filter { it.isDigit() })) {
            _authError.value = "Enter a valid 10-digit mobile number"
            return
        }
        issueOtp(
            mobile = profile.mobileNumber,
            purpose = "Reset SuperDay Login Password",
            action = PendingOtpAction.PasswordReset(newMobile, newPassword)
        )
    }

    private fun issueOtp(mobile: String, purpose: String, action: PendingOtpAction) {
        _otpChallenge.value = OtpChallenge(
            code = SecurityUtils.generateOtp(),
            purposeLabel = purpose,
            maskedPhone = SecurityUtils.maskMobile(mobile),
            expiresAtMillis = System.currentTimeMillis() + OTP_VALIDITY_MS,
            attemptsLeft = 3,
            pendingAction = action
        )
    }

    fun resendOtp() {
        val current = _otpChallenge.value ?: return
        _otpChallenge.value = current.copy(
            code = SecurityUtils.generateOtp(),
            expiresAtMillis = System.currentTimeMillis() + OTP_VALIDITY_MS,
            attemptsLeft = 3,
            errorText = null
        )
    }

    fun cancelOtp() {
        _otpChallenge.value = null
    }

    fun verifyOtpAndExecute(enteredCode: String, profile: UserProfile?, onCompleted: () -> Unit = {}) {
        val challenge = _otpChallenge.value ?: return
        if (System.currentTimeMillis() > challenge.expiresAtMillis) {
            _otpChallenge.value = challenge.copy(errorText = "OTP expired. Tap Resend OTP.")
            return
        }
        if (enteredCode.trim() != challenge.code) {
            val remaining = challenge.attemptsLeft - 1
            if (remaining <= 0) {
                _otpChallenge.value = null
                _bannerMessage.value = "OTP cancelled after 3 incorrect attempts."
            } else {
                _otpChallenge.value = challenge.copy(
                    attemptsLeft = remaining,
                    errorText = "Invalid OTP. $remaining attempt(s) left."
                )
            }
            return
        }

        val action = challenge.pendingAction
        _otpChallenge.value = null

        viewModelScope.launch {
            _isSubmitting.value = true
            when (action) {
                is PendingOtpAction.Deposit -> {
                    val user = profile ?: run {
                        _isSubmitting.value = false
                        _bannerMessage.value = "Profile not loaded"
                        return@launch
                    }
                    repository.submitDepositRequest(user, action.amount, action.utrNumber)
                        .onSuccess {
                            _bannerMessage.value = "Deposit ${FormatUtils.formatInr(action.amount)} sent to Admin for approval!"
                            onCompleted()
                        }
                        .onFailure {
                            _bannerMessage.value = it.localizedMessage ?: "Deposit submission failed"
                        }
                }
                is PendingOtpAction.Withdrawal -> {
                    val user = profile ?: run {
                        _isSubmitting.value = false
                        _bannerMessage.value = "Profile not loaded"
                        return@launch
                    }
                    repository.submitWithdrawalRequest(user, action.amount, action.payoutDestination)
                        .onSuccess {
                            _bannerMessage.value = "Withdrawal request ${FormatUtils.formatInr(action.amount)} sent to Admin!"
                            onCompleted()
                        }
                        .onFailure {
                            _bannerMessage.value = it.localizedMessage ?: "Withdrawal submission failed"
                        }
                }
                is PendingOtpAction.PasswordReset -> {
                    repository.resetMobilePassword(action.newMobile, action.newPassword)
                        .onSuccess {
                            _authError.value = null
                            _isMobileUnlocked.value = true
                            _bannerMessage.value = "Password updated & logged in!"
                            onCompleted()
                        }
                        .onFailure {
                            _authError.value = it.localizedMessage ?: "Failed to reset password"
                        }
                }
            }
            _isSubmitting.value = false
        }
    }

    fun adminApproveDeposit(request: DepositRequest) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.approveDepositRequest(request)
                .onSuccess {
                    _bannerMessage.value = "Approved ${FormatUtils.formatInr(request.totalCredit)} for ${request.userName}"
                }
                .onFailure {
                    _bannerMessage.value = it.localizedMessage ?: "Approval failed"
                }
            _isSubmitting.value = false
        }
    }

    fun adminRejectDeposit(request: DepositRequest) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.rejectDepositRequest(request)
                .onSuccess { _bannerMessage.value = "Deposit request rejected" }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Reject failed" }
            _isSubmitting.value = false
        }
    }

    fun adminApproveWithdrawal(request: WithdrawalRequest) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.approveWithdrawalRequest(request)
                .onSuccess {
                    _bannerMessage.value = "Withdrawal ${FormatUtils.formatInr(request.amount)} approved & settled"
                }
                .onFailure {
                    _bannerMessage.value = it.localizedMessage ?: "Approval failed"
                }
            _isSubmitting.value = false
        }
    }

    fun adminRejectWithdrawal(request: WithdrawalRequest) {
        viewModelScope.launch {
            _isSubmitting.value = true
            repository.rejectWithdrawalRequest(request)
                .onSuccess { _bannerMessage.value = "Withdrawal request rejected" }
                .onFailure { _bannerMessage.value = it.localizedMessage ?: "Reject failed" }
            _isSubmitting.value = false
        }
    }

    private companion object {
        const val TAG = "SuperDayVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val OTP_VALIDITY_MS = 120_000L
    }
}
