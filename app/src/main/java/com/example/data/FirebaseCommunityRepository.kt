package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.ceil

@Keep
@IgnoreExtraProperties
data class UserAccountDoc(
    @DocumentId val id: String = "",
    val uid: String = "",
    val email: String = "",
    val displayName: String = "",
    val role: String = "USER",
    val status: String = "ACTIVE",
    val licenseExpiresAt: Timestamp? = null,
    val lastRedeemedCode: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isAdminRole: Boolean
        get() = role.equals("ADMIN", ignoreCase = true) && status.equals("ACTIVE", ignoreCase = true)

    val isBlockedAccount: Boolean
        get() = status.equals("BLOCKED", ignoreCase = true)

    fun hasActiveLicense(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (isBlockedAccount) return false
        if (isAdminRole) return true
        val expMillis = licenseExpiresAt?.toDate()?.time ?: return false
        return expMillis > nowMillis
    }

    fun daysRemaining(nowMillis: Long = System.currentTimeMillis()): Int {
        if (isAdminRole) return 9999
        val expMillis = licenseExpiresAt?.toDate()?.time ?: return 0
        val diff = expMillis - nowMillis
        if (diff <= 0L) return 0
        return ceil(diff / 86_400_000.0).toInt().coerceAtLeast(1)
    }

    fun formattedExpiryUtc(): String {
        val date = licenseExpiresAt?.toDate() ?: return ""
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(date)
    }
}

@Keep
@IgnoreExtraProperties
data class LicenseKeyDoc(
    @DocumentId val id: String = "",
    val code: String = "",
    val durationDays: Long = 30L,
    val planLabel: String = "VIP 30D",
    val redeemed: Boolean = false,
    val redeemedByUid: String? = null,
    val redeemedByEmail: String? = null,
    val redeemedAt: Timestamp? = null,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VipTipDoc(
    @DocumentId val id: String = "",
    val visibility: String = "VIP",
    val sport: String = "FOOTBALL",
    val title: String = "",
    val selectionsText: String = "",
    val combinedOdd: Double = 1.50,
    val confidenceLabel: String = "Grau A",
    val note: String = "",
    val status: String = "OPEN",
    val sentToTelegram: Boolean = false,
    val authorUid: String = "",
    val authorName: String = "Admin",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun formattedCreatedAt(): String {
        val date = (createdAt ?: updatedAt)?.toDate() ?: return ""
        val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault())
        return fmt.format(date)
    }
}

@Keep
@IgnoreExtraProperties
data class ChatMessageDoc(
    @DocumentId val id: String = "",
    val visibility: String = "VIP",
    val authorUid: String = "",
    val authorName: String = "",
    val authorRole: String = "USER",
    val message: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val isAdminAuthor: Boolean
        get() = authorRole.equals("ADMIN", ignoreCase = true)
}

@Keep
@IgnoreExtraProperties
data class AppSettingsDoc(
    @DocumentId val id: String = "global",
    val globalAnnouncement: String = "",
    val chatEnabled: Boolean = true,
    val telegramJoinUrl: String = "",
    val supportContact: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TelegramSecretDoc(
    @DocumentId val id: String = "telegram",
    val botToken: String = "",
    val channelId: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isConfigured: Boolean
        get() = botToken.isNotBlank() && channelId.isNotBlank()
}

data class PublishVipTipOutcome(
    val tipId: String,
    val telegramSent: Boolean,
    val telegramError: String = ""
)

/**
 * Firestore repository backed by the provisioned named database from R.string.firestore_database_id.
 * Enforces 1:1 parity with firestore.rules for paths, field sets, server timestamps, and query filters.
 */
class FirebaseCommunityRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val telegramPublisher: TelegramPublisher = TelegramPublisher()
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val secureRandom = SecureRandom()

    private fun requireUser(): FirebaseUser {
        return auth.currentUser
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    suspend fun ensureUserProfile(user: FirebaseUser): Result<UserAccountDoc> {
        val path = "users/${user.uid}"
        return try {
            val docRef = db.collection("users").document(user.uid)
            val snap = docRef.get().await()
            val cleanEmail = user.email.orEmpty().trim().take(160)
            val cleanName = user.displayName.orEmpty().trim()
                .ifBlank { cleanEmail.substringBefore("@").ifBlank { "BetQuant User" } }
                .take(80)

            if (!snap.exists()) {
                val isBootstrapAdmin = cleanEmail.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
                val role = if (isBootstrapAdmin) "ADMIN" else "USER"
                val payload = mapOf(
                    "uid" to user.uid,
                    "email" to cleanEmail,
                    "displayName" to cleanName,
                    "role" to role,
                    "status" to "ACTIVE",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                val createdSnap = docRef.get().await()
                val model = createdSnap.toObject(
                    UserAccountDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserAccountDoc(
                    id = user.uid,
                    uid = user.uid,
                    email = cleanEmail,
                    displayName = cleanName,
                    role = role,
                    status = "ACTIVE"
                )
                Result.success(model)
            } else {
                val existing = snap.toObject(
                    UserAccountDoc::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ) ?: UserAccountDoc(id = user.uid, uid = user.uid, email = cleanEmail, displayName = cleanName)

                if (existing.displayName != cleanName || existing.email != cleanEmail) {
                    docRef.update(
                        mapOf(
                            "displayName" to cleanName,
                            "email" to cleanEmail,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                Result.success(existing.copy(displayName = cleanName, email = cleanEmail))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    fun observeCurrentUser(userId: String): Flow<UserAccountDoc?> = flow {
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserAccountDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeGlobalSettings(): Flow<AppSettingsDoc> = flow {
        val uid = auth.currentUser?.uid
        val path = "app_settings/global"
        emitAll(
            db.collection("app_settings").document("global")
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) AppSettingsDoc()
                    else snap.toObject(AppSettingsDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: AppSettingsDoc()
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (uid != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeVipTips(): Flow<List<VipTipDoc>> = flow {
        val uid = auth.currentUser?.uid
        val path = "vip_tips"
        emitAll(
            db.collection("vip_tips")
                .whereEqualTo("visibility", "VIP")
                .limit(60)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VipTipDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (uid != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeChatMessages(): Flow<List<ChatMessageDoc>> = flow {
        val uid = auth.currentUser?.uid
        val path = "chat_messages"
        emitAll(
            db.collection("chat_messages")
                .whereEqualTo("visibility", "VIP")
                .limit(80)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessageDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (uid != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllUsers(): Flow<List<UserAccountDoc>> = flow {
        val uid = auth.currentUser?.uid
        val path = "users"
        emitAll(
            db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(UserAccountDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedWith(
                            compareByDescending<UserAccountDoc> { it.isAdminRole }
                                .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                        )
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (uid != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeAllLicenseKeys(): Flow<List<LicenseKeyDoc>> = flow {
        val uid = auth.currentUser?.uid
        val path = "license_keys"
        emitAll(
            db.collection("license_keys")
                .snapshots()
                .map { snap ->
                    snap.toObjects(LicenseKeyDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (uid != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTelegramSecret(): Flow<TelegramSecretDoc> = flow {
        val uid = auth.currentUser?.uid
        val path = "admin_secrets/telegram"
        emitAll(
            db.collection("admin_secrets").document("telegram")
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) TelegramSecretDoc()
                    else snap.toObject(TelegramSecretDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: TelegramSecretDoc()
                }
                .catch { error ->
                    val firestoreError = unwrapFirestoreError(error)
                    if (firestoreError == null && error is CancellationException) throw error
                    if (uid != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(firestoreError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    /**
     * Atomically redeems an admin-generated single-use license key and extends the current
     * user's licenseExpiresAt timestamp in one Firestore WriteBatch verified by getAfter() rules.
     */
    suspend fun redeemLicenseKey(rawCode: String): Result<Int> {
        val code = rawCode.trim().uppercase(Locale.US)
        if (!KEY_CODE_REGEX.matches(code)) {
            return Result.failure(IllegalArgumentException("Formato de código inválido (ex: BQ-30D-XXXX-XXXX)."))
        }
        val path = "license_keys/$code"
        return try {
            val user = requireUser()
            val keyRef = db.collection("license_keys").document(code)
            val userRef = db.collection("users").document(user.uid)

            val keySnap = keyRef.get().await()
            if (!keySnap.exists()) {
                return Result.failure(IllegalArgumentException("Código de licença não encontrado."))
            }
            val keyDoc = keySnap.toObject(
                LicenseKeyDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalArgumentException("Código inválido."))

            if (keyDoc.redeemed) {
                return Result.failure(IllegalStateException("Este código de licença já foi utilizado."))
            }

            val userSnap = userRef.get().await()
            val userDoc = userSnap.toObject(
                UserAccountDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Perfil de utilizador não encontrado."))

            if (userDoc.isBlockedAccount) {
                return Result.failure(IllegalStateException("A tua conta está bloqueada pelo Admin."))
            }

            val nowMillis = System.currentTimeMillis()
            val existingExpMillis = userDoc.licenseExpiresAt?.toDate()?.time ?: 0L
            val baseMillis = maxOf(nowMillis, existingExpMillis)
            val days = keyDoc.durationDays.toInt().coerceIn(1, 730)
            val newExpiry = Timestamp(Date(baseMillis + days * 86_400_000L))

            val batch = db.batch()
            batch.update(
                keyRef,
                mapOf(
                    "redeemed" to true,
                    "redeemedByUid" to user.uid,
                    "redeemedByEmail" to user.email.orEmpty().take(160),
                    "redeemedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                userRef,
                mapOf(
                    "licenseExpiresAt" to newExpiry,
                    "lastRedeemedCode" to code,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(days)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun sendChatMessage(authorName: String, isAdmin: Boolean, rawMessage: String): Result<Unit> {
        val message = rawMessage.trim().take(500)
        if (message.isBlank()) return Result.failure(IllegalArgumentException("Mensagem vazia."))
        val path = "chat_messages"
        return try {
            val user = requireUser()
            val docRef = db.collection("chat_messages").document()
            val payload = mapOf(
                "visibility" to "VIP",
                "authorUid" to user.uid,
                "authorName" to authorName.trim().ifBlank { "Membro VIP" }.take(80),
                "authorRole" to if (isAdmin) "ADMIN" else "USER",
                "message" to message,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateUserLicense(targetUid: String, operation: String, days: Int): Result<Unit> {
        val path = "users/$targetUid"
        return try {
            requireUser()
            require(targetUid.isNotBlank()) { "Target UID cannot be blank" }
            val userRef = db.collection("users").document(targetUid)
            val snap = userRef.get().await()
            val existing = snap.toObject(
                UserAccountDoc::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            ) ?: return Result.failure(IllegalStateException("Utilizador não encontrado."))

            val updates: Map<String, Any?> = when (operation.uppercase(Locale.US)) {
                "EXTEND" -> {
                    val safeDays = days.coerceIn(1, 730)
                    val nowMillis = System.currentTimeMillis()
                    val currentExp = existing.licenseExpiresAt?.toDate()?.time ?: 0L
                    val base = maxOf(nowMillis, currentExp)
                    mapOf(
                        "status" to "ACTIVE",
                        "licenseExpiresAt" to Timestamp(Date(base + safeDays * 86_400_000L)),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                }
                "REVOKE" -> mapOf(
                    "licenseExpiresAt" to Timestamp(Date(System.currentTimeMillis() - 60_000L)),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                "BLOCK" -> mapOf(
                    "status" to "BLOCKED",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                "UNBLOCK" -> mapOf(
                    "status" to "ACTIVE",
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                else -> return Result.failure(IllegalArgumentException("Operação inválida: $operation"))
            }

            userRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminGenerateLicenseKey(days: Int, planLabel: String): Result<String> {
        val safeDays = days.coerceIn(1, 730)
        val safeLabel = planLabel.trim().ifBlank { "VIP ${safeDays}D" }.take(40)
        val code = buildLicenseCode(safeDays)
        val path = "license_keys/$code"
        return try {
            val admin = requireUser()
            val payload = mapOf(
                "code" to code,
                "durationDays" to safeDays,
                "planLabel" to safeLabel,
                "redeemed" to false,
                "createdByUid" to admin.uid,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("license_keys").document(code).set(payload).await()
            Result.success(code)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminPublishVipTip(
        authorName: String,
        sport: String,
        title: String,
        selectionsText: String,
        combinedOdd: Double,
        confidenceLabel: String,
        note: String,
        sendToTelegram: Boolean,
        telegramSecret: TelegramSecretDoc,
        publicChannelUrl: String
    ): Result<PublishVipTipOutcome> {
        val cleanTitle = title.trim().take(160)
        val cleanSelections = selectionsText.trim().take(2000)
        if (cleanTitle.isBlank() || cleanSelections.isBlank()) {
            return Result.failure(IllegalArgumentException("Título e seleções são obrigatórios."))
        }
        val cleanSport = sport.trim().uppercase(Locale.US).ifBlank { "FOOTBALL" }.take(32)
        val cleanOdd = combinedOdd.coerceIn(1.01, 9999.0)
        val cleanConf = confidenceLabel.trim().ifBlank { "Grau A" }.take(60)
        val cleanNote = note.trim().take(500)
        val cleanAuthor = authorName.trim().ifBlank { "Admin" }.take(80)

        var path = "vip_tips"
        return try {
            val admin = requireUser()
            var telegramResult = TelegramDeliveryResult(sent = false)
            if (sendToTelegram) {
                telegramResult = telegramPublisher.publishTipToChannel(
                    botToken = telegramSecret.botToken,
                    channelId = telegramSecret.channelId,
                    sport = cleanSport,
                    title = cleanTitle,
                    selectionsText = cleanSelections,
                    combinedOdd = cleanOdd,
                    confidenceLabel = cleanConf,
                    note = cleanNote,
                    publicChannelUrl = publicChannelUrl
                )
            }

            val docRef = db.collection("vip_tips").document()
            path = docRef.path
            val payload = mapOf(
                "visibility" to "VIP",
                "sport" to cleanSport,
                "title" to cleanTitle,
                "selectionsText" to cleanSelections,
                "combinedOdd" to cleanOdd,
                "confidenceLabel" to cleanConf,
                "note" to cleanNote,
                "status" to "OPEN",
                "sentToTelegram" to telegramResult.sent,
                "authorUid" to admin.uid,
                "authorName" to cleanAuthor,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                PublishVipTipOutcome(
                    tipId = docRef.id,
                    telegramSent = telegramResult.sent,
                    telegramError = telegramResult.error
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminUpdateTipStatus(tipId: String, status: String): Result<Unit> {
        val cleanStatus = status.trim().uppercase(Locale.US)
        if (cleanStatus !in setOf("OPEN", "WON", "LOST", "VOID")) {
            return Result.failure(IllegalArgumentException("Estado inválido."))
        }
        val path = "vip_tips/$tipId"
        return try {
            requireUser()
            require(tipId.isNotBlank())
            db.collection("vip_tips").document(tipId).update(
                mapOf(
                    "status" to cleanStatus,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteTip(tipId: String): Result<Unit> {
        val path = "vip_tips/$tipId"
        return try {
            requireUser()
            require(tipId.isNotBlank())
            db.collection("vip_tips").document(tipId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adminDeleteChatMessage(msgId: String): Result<Unit> {
        val path = "chat_messages/$msgId"
        return try {
            requireUser()
            require(msgId.isNotBlank())
            db.collection("chat_messages").document(msgId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSaveGlobalSettings(settings: AppSettingsDoc): Result<Unit> {
        val path = "app_settings/global"
        return try {
            requireUser()
            val payload = mapOf(
                "globalAnnouncement" to settings.globalAnnouncement.trim().take(300),
                "chatEnabled" to settings.chatEnabled,
                "telegramJoinUrl" to settings.telegramJoinUrl.trim().take(300),
                "supportContact" to settings.supportContact.trim().take(160),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("app_settings").document("global").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun adminSaveTelegramSecret(botToken: String, channelId: String): Result<TelegramDeliveryResult> {
        val cleanToken = botToken.trim().take(160)
        val cleanChannel = channelId.trim().take(100)
        val path = "admin_secrets/telegram"
        return try {
            requireUser()
            val verify = if (cleanToken.isNotBlank()) {
                telegramPublisher.verifyBotToken(cleanToken)
            } else {
                TelegramDeliveryResult(true, "Limpo")
            }
            val payload = mapOf(
                "botToken" to cleanToken,
                "channelId" to cleanChannel,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("admin_secrets").document("telegram").set(payload).await()
            Result.success(verify)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    private fun buildLicenseCode(days: Int): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        fun chunk(len: Int): String = buildString(len) {
            repeat(len) { append(alphabet[secureRandom.nextInt(alphabet.length)]) }
        }
        return "BQ-${days}D-${chunk(4)}-${chunk(4)}"
    }

    companion object {
        const val BOOTSTRAP_ADMIN_EMAIL = "nuno.revez@gmail.com"
        private val KEY_CODE_REGEX = Regex("^[A-Z0-9_\\-]{6,40}$")

        fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
            generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
    }
}
