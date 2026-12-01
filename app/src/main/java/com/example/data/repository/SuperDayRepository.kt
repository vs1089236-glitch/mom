package com.example.data.repository

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.model.DepositRequest
import com.example.data.model.LiveFeedItem
import com.example.data.model.LivePoolSummary
import com.example.data.model.SuperDayConstants
import com.example.data.model.UserProfile
import com.example.data.model.WalletTransaction
import com.example.data.model.WithdrawalRequest
import com.example.data.util.FormatUtils
import com.example.data.util.OperationType
import com.example.data.util.SecurityUtils
import com.example.data.util.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class SuperDayRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun checkIsAdmin(userId: String): Boolean {
        val user = auth.currentUser
        if (user != null && user.isEmailVerified && user.email == SuperDayConstants.ADMIN_EMAIL) {
            return true
        }
        return try {
            val snap = db.collection("admins").document(userId).get().await()
            snap.exists()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val docRef = db.collection("users").document(userId)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    rethrowOrLog(error, OperationType.GET, docRef.path, uid)
                }
        )
    }

    fun observeTransactions(userId: String): Flow<List<WalletTransaction>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        val path = "users/$userId/transactions"
        emitAll(
            db.collection("users").document(userId).collection("transactions")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WalletTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    rethrowOrLog(error, OperationType.LIST, path, uid)
                }
        )
    }

    fun observeUserDeposits(userId: String): Flow<List<DepositRequest>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        emitAll(
            db.collection("depositRequests")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DepositRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    rethrowOrLog(error, OperationType.LIST, "depositRequests", uid)
                }
        )
    }

    fun observeUserWithdrawals(userId: String): Flow<List<WithdrawalRequest>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "User mismatch" }
        emitAll(
            db.collection("withdrawalRequests")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WithdrawalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    rethrowOrLog(error, OperationType.LIST, "withdrawalRequests", uid)
                }
        )
    }

    fun observeLivePool(): Flow<LivePoolSummary> = flow {
        val uid = requireUserId()
        val docRef = db.collection("livePool").document("main")
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(LivePoolSummary::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: LivePoolSummary()
                    } else {
                        LivePoolSummary()
                    }
                }
                .catch { error ->
                    rethrowOrLog(error, OperationType.GET, docRef.path, uid)
                }
        )
    }

    fun observeLiveFeed(): Flow<List<LiveFeedItem>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("liveFeed")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(LiveFeedItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                        .take(25)
                }
                .catch { error ->
                    rethrowOrLog(error, OperationType.LIST, "liveFeed", uid)
                }
        )
    }

    // Admin-only real-time streams (only collected when checkIsAdmin returns true)
    fun observeAllDeposits(): Flow<List<DepositRequest>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("depositRequests")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DepositRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    rethrowOrLog(error, OperationType.LIST, "depositRequests", uid)
                }
        )
    }

    fun observeAllWithdrawals(): Flow<List<WithdrawalRequest>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("withdrawalRequests")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(WithdrawalRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    rethrowOrLog(error, OperationType.LIST, "withdrawalRequests", uid)
                }
        )
    }

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.balance }
                }
                .catch { error ->
                    rethrowOrLog(error, OperationType.LIST, "users", uid)
                }
        )
    }

    suspend fun registerMobileAccount(
        displayName: String,
        mobileNumber: String,
        password: String,
        referredByCode: String?
    ): Result<UserProfile> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            val user = auth.currentUser ?: error("Not signed in")
            val cleanName = displayName.trim().ifBlank { user.displayName ?: "SuperDay Member" }.take(60)
            val cleanMobile = mobileNumber.filter { it.isDigit() }
            require(SecurityUtils.isValidIndianMobile(cleanMobile)) {
                "Enter a valid 10-digit mobile number"
            }
            require(password.length >= 6) {
                "Password must be at least 6 characters"
            }

            val cleanRefInput = referredByCode?.trim()?.uppercase()?.takeIf { it.isNotBlank() }
            if (cleanRefInput != null) {
                val refSnap = db.collection("referralCodes").document(cleanRefInput).get().await()
                require(refSnap.exists()) { "Referral code '$cleanRefInput' not found" }
                require(refSnap.getString("ownerUid") != uid) { "You cannot refer yourself" }
            }

            val salt = SecurityUtils.generateSaltHex()
            val hash = SecurityUtils.hashPassword(password, salt)
            val ownRefCode = "SD" + uid.replace(Regex("[^a-zA-Z0-9]"), "").take(6).uppercase().padEnd(6, 'X')

            val userRef = db.collection("users").document(uid)
            val refIndexRef = db.collection("referralCodes").document(ownRefCode)
            docPath = userRef.path

            val userPayload = mapOf(
                "userId" to uid,
                "displayName" to cleanName,
                "email" to (user.email ?: "").take(120),
                "mobileNumber" to cleanMobile,
                "passwordHash" to hash,
                "passwordSalt" to salt,
                "balance" to 0L,
                "totalDeposited" to 0L,
                "totalCommission" to 0L,
                "totalWithdrawn" to 0L,
                "referralCode" to ownRefCode,
                "referredByCode" to cleanRefInput,
                "referralEarnings" to 0L,
                "referralCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null } as Map<String, Any>

            val refPayload = mapOf(
                "ownerUid" to uid,
                "referralCode" to ownRefCode,
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(userRef, userPayload)
            batch.set(refIndexRef, refPayload)
            batch.commit().await()

            val createdSnap = userRef.get().await()
            val profile = createdSnap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: error("Failed to load registered profile")
            Result.success(profile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun resetMobilePassword(
        newMobileNumber: String?,
        newPassword: String
    ): Result<Unit> {
        var docPath = "users"
        return try {
            val uid = requireUserId()
            require(newPassword.length >= 6) { "Password must be at least 6 characters" }
            val userRef = db.collection("users").document(uid)
            docPath = userRef.path
            val salt = SecurityUtils.generateSaltHex()
            val hash = SecurityUtils.hashPassword(newPassword, salt)
            val updates = mutableMapOf<String, Any>(
                "passwordHash" to hash,
                "passwordSalt" to salt,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!newMobileNumber.isNullOrBlank()) {
                val cleanMobile = newMobileNumber.filter { it.isDigit() }
                require(SecurityUtils.isValidIndianMobile(cleanMobile)) {
                    "Enter a valid 10-digit mobile number"
                }
                updates["mobileNumber"] = cleanMobile
            }
            userRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitDepositRequest(
        profile: UserProfile,
        amount: Long,
        utrNumber: String
    ): Result<Unit> {
        var docPath = "depositRequests"
        return try {
            val uid = requireUserId()
            require(amount in SuperDayConstants.MIN_DEPOSIT_INR..SuperDayConstants.MAX_DEPOSIT_INR) {
                "Deposit must be between ₹10,000 and ₹1,00,000"
            }
            val cleanUtr = utrNumber.trim().take(40)
            require(cleanUtr.length >= 6) {
                "Enter a valid UTR / UPI reference number (min 6 characters)"
            }

            val commission = (amount * SuperDayConstants.COMMISSION_RATE_PERCENT) / 100L
            val totalCredit = amount + commission

            val txDoc = db.collection("users").document(uid).collection("transactions").document()
            val reqDoc = db.collection("depositRequests").document()
            val feedDoc = db.collection("liveFeed").document()
            docPath = reqDoc.path

            val txPayload = mapOf(
                "userId" to uid,
                "type" to "deposit",
                "amount" to amount,
                "commissionAmount" to commission,
                "status" to "pending",
                "referenceCode" to cleanUtr,
                "note" to "UPI Deposit (+8% Commission ${FormatUtils.formatInr(commission)})",
                "otpVerified" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val reqPayload = mapOf(
                "userId" to uid,
                "mobileNumber" to profile.mobileNumber,
                "userName" to profile.displayName.take(60),
                "amount" to amount,
                "commission" to commission,
                "totalCredit" to totalCredit,
                "upiId" to SuperDayConstants.OFFICIAL_UPI_ID,
                "utrNumber" to cleanUtr,
                "otpVerified" to true,
                "status" to "pending",
                "userTxId" to txDoc.id,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val feedPayload = mapOf(
                "userId" to uid,
                "maskedPhone" to SecurityUtils.maskMobile(profile.mobileNumber),
                "eventType" to "deposit_pending",
                "amount" to amount,
                "commission" to commission,
                "label" to "${FormatUtils.formatInr(amount)} Deposit (+8% Bonus)",
                "visibility" to "public",
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(txDoc, txPayload)
            batch.set(reqDoc, reqPayload)
            batch.set(feedDoc, feedPayload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun submitWithdrawalRequest(
        profile: UserProfile,
        amount: Long,
        payoutDestination: String
    ): Result<Unit> {
        var docPath = "withdrawalRequests"
        return try {
            val uid = requireUserId()
            require(amount in SuperDayConstants.MIN_WITHDRAWAL_INR..SuperDayConstants.MAX_WITHDRAWAL_INR) {
                "Withdrawal must be between ₹1,000 and ₹1,00,000"
            }
            require(amount <= profile.balance) {
                "Insufficient wallet balance (${FormatUtils.formatInr(profile.balance)})"
            }
            val cleanDest = payoutDestination.trim().take(120)
            require(cleanDest.length >= 4) {
                "Enter a valid UPI ID or Bank Account/IFSC"
            }

            val txDoc = db.collection("users").document(uid).collection("transactions").document()
            val reqDoc = db.collection("withdrawalRequests").document()
            val feedDoc = db.collection("liveFeed").document()
            docPath = reqDoc.path

            val txPayload = mapOf(
                "userId" to uid,
                "type" to "withdrawal",
                "amount" to amount,
                "commissionAmount" to 0L,
                "status" to "pending",
                "referenceCode" to cleanDest,
                "note" to "Withdrawal request to $cleanDest",
                "otpVerified" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val reqPayload = mapOf(
                "userId" to uid,
                "mobileNumber" to profile.mobileNumber,
                "userName" to profile.displayName.take(60),
                "amount" to amount,
                "payoutDestination" to cleanDest,
                "otpVerified" to true,
                "status" to "pending",
                "userTxId" to txDoc.id,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val feedPayload = mapOf(
                "userId" to uid,
                "maskedPhone" to SecurityUtils.maskMobile(profile.mobileNumber),
                "eventType" to "withdrawal_pending",
                "amount" to amount,
                "commission" to 0L,
                "label" to "${FormatUtils.formatInr(amount)} Withdrawal Requested",
                "visibility" to "public",
                "createdAt" to FieldValue.serverTimestamp()
            )

            val batch = db.batch()
            batch.set(txDoc, txPayload)
            batch.set(reqDoc, reqPayload)
            batch.set(feedDoc, feedPayload)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun approveDepositRequest(request: DepositRequest, adminNote: String = "Approved by Admin"): Result<Unit> {
        val reqRef = db.collection("depositRequests").document(request.id)
        return try {
            val adminUid = requireUserId()
            db.runTransaction { tx ->
                // 1. ALL READS FIRST
                val reqSnap = tx.get(reqRef)
                val status = reqSnap.getString("status") ?: ""
                check(status == "pending") { "Deposit request already processed ($status)" }

                val targetUserRef = db.collection("users").document(request.userId)
                val targetUserSnap = tx.get(targetUserRef)
                check(targetUserSnap.exists()) { "User profile not found" }

                val poolRef = db.collection("livePool").document("main")
                val poolSnap = tx.get(poolRef)

                val referredByCode = targetUserSnap.getString("referredByCode")?.takeIf { it.isNotBlank() }
                var referrerUserRef = null as com.google.firebase.firestore.DocumentReference?
                var referrerSnap: DocumentSnapshot? = null
                if (referredByCode != null) {
                    val refCodeSnap = tx.get(db.collection("referralCodes").document(referredByCode))
                    val ownerUid = refCodeSnap.getString("ownerUid")
                    if (!ownerUid.isNullOrBlank() && ownerUid != request.userId) {
                        val candidateRef = db.collection("users").document(ownerUid)
                        val candidateSnap = tx.get(candidateRef)
                        if (candidateSnap.exists()) {
                            referrerUserRef = candidateRef
                            referrerSnap = candidateSnap
                        }
                    }
                }

                // 2. ALL WRITES AFTER READS
                val currentBalance = targetUserSnap.getLong("balance") ?: 0L
                val currentDeposited = targetUserSnap.getLong("totalDeposited") ?: 0L
                val currentCommission = targetUserSnap.getLong("totalCommission") ?: 0L

                tx.update(
                    reqRef,
                    mapOf(
                        "status" to "approved",
                        "adminNote" to adminNote.take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val userTxRef = targetUserRef.collection("transactions").document(request.userTxId)
                tx.update(
                    userTxRef,
                    mapOf(
                        "status" to "approved",
                        "note" to "Credited ${FormatUtils.formatInr(request.totalCredit)} (incl. 8% commission)",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.update(
                    targetUserRef,
                    mapOf(
                        "balance" to (currentBalance + request.totalCredit),
                        "totalDeposited" to (currentDeposited + request.amount),
                        "totalCommission" to (currentCommission + request.commission),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (referrerUserRef != null && referrerSnap != null) {
                    val refBonus = (request.amount * SuperDayConstants.REFERRAL_BONUS_PERCENT) / 100L
                    if (refBonus > 0L) {
                        val refBal = referrerSnap.getLong("balance") ?: 0L
                        val refEarn = referrerSnap.getLong("referralEarnings") ?: 0L
                        val refCount = referrerSnap.getLong("referralCount") ?: 0L
                        tx.update(
                            referrerUserRef,
                            mapOf(
                                "balance" to (refBal + refBonus),
                                "referralEarnings" to (refEarn + refBonus),
                                "referralCount" to (refCount + 1L),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        val refTxRef = referrerUserRef.collection("transactions").document()
                        tx.set(
                            refTxRef,
                            mapOf(
                                "userId" to referrerUserRef.id,
                                "type" to "referral",
                                "amount" to refBonus,
                                "commissionAmount" to 0L,
                                "status" to "approved",
                                "referenceCode" to (referredByCode ?: ""),
                                "note" to "5% Referral Bonus from ${SecurityUtils.maskMobile(request.mobileNumber)}",
                                "otpVerified" to true,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                val prevPoolAmt = if (poolSnap.exists()) poolSnap.getLong("totalPoolAmount") ?: 0L else 0L
                val prevPoolComm = if (poolSnap.exists()) poolSnap.getLong("totalCommissionPaid") ?: 0L else 0L
                val prevContribs = if (poolSnap.exists()) poolSnap.getLong("activeContributors") ?: 0L else 0L

                val poolData = mapOf(
                    "poolName" to "SuperDay Growth Pool",
                    "totalPoolAmount" to (prevPoolAmt + request.amount),
                    "totalCommissionPaid" to (prevPoolComm + request.commission),
                    "activeContributors" to (prevContribs + 1L),
                    "commissionRatePercent" to SuperDayConstants.COMMISSION_RATE_PERCENT,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (poolSnap.exists()) {
                    tx.update(poolRef, poolData)
                } else {
                    tx.set(poolRef, poolData)
                }

                val feedRef = db.collection("liveFeed").document()
                tx.set(
                    feedRef,
                    mapOf(
                        "userId" to adminUid,
                        "maskedPhone" to SecurityUtils.maskMobile(request.mobileNumber),
                        "eventType" to "deposit_approved",
                        "amount" to request.totalCredit,
                        "commission" to request.commission,
                        "label" to "${FormatUtils.formatInr(request.totalCredit)} Credited (8% Comm.)",
                        "visibility" to "public",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, reqRef.path)
            Result.failure(e)
        }
    }

    suspend fun rejectDepositRequest(request: DepositRequest, reason: String = "UTR verification failed"): Result<Unit> {
        val reqRef = db.collection("depositRequests").document(request.id)
        return try {
            requireUserId()
            val userTxRef = db.collection("users").document(request.userId)
                .collection("transactions").document(request.userTxId)
            val batch = db.batch()
            batch.update(
                reqRef,
                mapOf(
                    "status" to "rejected",
                    "adminNote" to reason.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userTxRef,
                mapOf(
                    "status" to "rejected",
                    "note" to reason.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, reqRef.path)
            Result.failure(e)
        }
    }

    suspend fun approveWithdrawalRequest(request: WithdrawalRequest, adminNote: String = "Payout settled"): Result<Unit> {
        val reqRef = db.collection("withdrawalRequests").document(request.id)
        return try {
            val adminUid = requireUserId()
            db.runTransaction { tx ->
                val reqSnap = tx.get(reqRef)
                val status = reqSnap.getString("status") ?: ""
                check(status == "pending") { "Withdrawal request already processed ($status)" }

                val targetUserRef = db.collection("users").document(request.userId)
                val targetUserSnap = tx.get(targetUserRef)
                check(targetUserSnap.exists()) { "User profile not found" }

                val currentBalance = targetUserSnap.getLong("balance") ?: 0L
                val currentWithdrawn = targetUserSnap.getLong("totalWithdrawn") ?: 0L
                check(currentBalance >= request.amount) {
                    "User balance (${FormatUtils.formatInr(currentBalance)}) is lower than withdrawal amount"
                }

                tx.update(
                    reqRef,
                    mapOf(
                        "status" to "approved",
                        "adminNote" to adminNote.take(200),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val userTxRef = targetUserRef.collection("transactions").document(request.userTxId)
                tx.update(
                    userTxRef,
                    mapOf(
                        "status" to "approved",
                        "note" to "Settled to ${request.payoutDestination}",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.update(
                    targetUserRef,
                    mapOf(
                        "balance" to (currentBalance - request.amount),
                        "totalWithdrawn" to (currentWithdrawn + request.amount),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                val feedRef = db.collection("liveFeed").document()
                tx.set(
                    feedRef,
                    mapOf(
                        "userId" to adminUid,
                        "maskedPhone" to SecurityUtils.maskMobile(request.mobileNumber),
                        "eventType" to "withdrawal_approved",
                        "amount" to request.amount,
                        "commission" to 0L,
                        "label" to "${FormatUtils.formatInr(request.amount)} Withdrawal Settled",
                        "visibility" to "public",
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, reqRef.path)
            Result.failure(e)
        }
    }

    suspend fun rejectWithdrawalRequest(request: WithdrawalRequest, reason: String = "Rejected by Admin"): Result<Unit> {
        val reqRef = db.collection("withdrawalRequests").document(request.id)
        return try {
            requireUserId()
            val userTxRef = db.collection("users").document(request.userId)
                .collection("transactions").document(request.userTxId)
            val batch = db.batch()
            batch.update(
                reqRef,
                mapOf(
                    "status" to "rejected",
                    "adminNote" to reason.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userTxRef,
                mapOf(
                    "status" to "rejected",
                    "note" to reason.take(200),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, reqRef.path)
            Result.failure(e)
        }
    }

    private fun rethrowOrLog(error: Throwable, op: OperationType, path: String, uid: String): Nothing {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        } else {
            Log.w("SuperDayRepo", "Stream error on $path: ${error.message}")
        }
        throw error
    }
}
